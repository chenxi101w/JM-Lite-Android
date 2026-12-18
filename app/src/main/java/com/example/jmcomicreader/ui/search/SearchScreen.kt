package com.example.jmreader.ui.search

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.border
import androidx.compose.material.icons.filled.Download
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.navigation.NavController
import com.example.jmreader.data.local.Book
import com.example.jmreader.ui.LocalBarCollapseProgress
import com.example.jmreader.ui.LocalBottomBarInset
import com.example.jmreader.ui.Routes
import com.example.jmreader.ui.UiState
import com.example.jmreader.ui.components.ComicGrid
import com.example.jmreader.data.local.SearchHistoryAgg
import com.example.jmreader.ui.components.BackToTopButton
import com.example.jmreader.ui.components.EmptyState
import com.example.jmreader.ui.components.ErrorState
import com.example.jmreader.ui.components.JmChip
import com.example.jmreader.ui.theme.JmMotion
import com.example.jmreader.ui.theme.JmSpace
import com.example.jmreader.ui.theme.jmTween
import kotlinx.coroutines.launch

/**
 * 轻量版搜索（v1.0.0）：只保留**关键词搜索** + 结果网格（点卡片进详情 / 下载 / 加载更多）。
 * 删除：模式切换（作者/标签/JM号）、排序/时间筛选、搜索历史、屏蔽菜单、标签输入与逻辑。
 * 搜索参数固定：keyword 模式 + 最新排序 + 全部时间（Python 侧默认值）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchBody(
    padding: androidx.compose.foundation.layout.PaddingValues,
    nav: NavController,
    vm: SearchViewModel,
    initialQuery: String? = null,
    initialMode: String = "keyword"
) {
    val state by vm.state.collectAsState()
    val keyword by vm.keyword.collectAsState()
    val downloadedIds by vm.downloadedIds.collectAsState()
    val downloadingIds by vm.downloadingIds.collectAsState()
    // v1.5.0：接上「设置 → 搜索 → 结果列数」（此前该配置读了但 UI 写死 columns=0，等于死配置）
    val gridColumns by vm.gridColumns.collectAsState()
    // v1.26.0：主页顶部分类快捷入口（内容就是关键词，点一下直接搜）
    val homeCategories by vm.homeCategories.collectAsState()
    val hasMore by vm.hasMore.collectAsState()
    // v1.2.0：区分「还没搜过」与「正在搜」——
    // VM 的初始 state 就是 UiState.Loading，此前一进搜索页就无谓地转圈（用户反馈）。
    val searched by vm.searched.collectAsState()
    // v2.1.6：没搜索时首页展示推荐（来自磁盘快照 + 后台刷新）
    val discover by vm.discover.collectAsState()
    // v1.28.0：首页改版新增
    val categoryBarMode by vm.categoryBarMode.collectAsState()
    val orderBy by vm.orderBy.collectAsState()
    val time by vm.time.collectAsState()
    val cardStyle by vm.cardStyle.collectAsState()
    val sortOptionsExpanded by vm.sortOptionsExpanded.collectAsState()

    // v1.1.8：搜索后收起输入法。
    // 两版尝试的经验（真机实测）：
    //   ① 只调 focusManager.clearFocus()          → 无效
    //   ② 再加 keyboardController?.hide()         → 对百度输入法仍无效
    //   ③ 直接走 Android 原生 IME 接口（本实现）  → 有效
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val view = androidx.compose.ui.platform.LocalView.current
    // 诊断日志（v1.1.8）：确认是否执行、以及原生 IME 是否接受请求
    val hideIme = {
        focusManager.clearFocus()
        keyboardController?.hide()
        val immResult = runCatching {
            val imm = context.getSystemService(android.content.Context.INPUT_METHOD_SERVICE)
                as android.view.inputmethod.InputMethodManager
            imm.hideSoftInputFromWindow(view.windowToken, 0)
        }.getOrElse { "异常: ${it.message}" }
        android.util.Log.i(
            "JmSearch",
            "hideIme 执行：controller=${if (keyboardController != null) "非空" else "null"}，immResult=$immResult，token=${view.windowToken != null}"
        )
    }

    // 兜底（v1.1.8）：**仅在本次搜索动作之后**才收键盘。
    // ⚠️ 不能写成「state 变为 Success 就收」—— 从别的页面回到搜索页时，
    // VM 里仍是上次的 Success 状态，会立刻把键盘收掉，导致用户点输入框也弹不出来。
    var pendingHide by remember { mutableStateOf(false) }
    LaunchedEffect(state) {
        if (pendingHide && state is UiState.Success) {
            pendingHide = false
            hideIme()
        }
    }

    // 结果列表滚动位置：切页后由 VM 记录的位置恢复
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    // 20261019 规范 §1.8：回顶按钮触发（滚过首项即显示）
    val showBackTop by remember { derivedStateOf { gridState.firstVisibleItemIndex > 0 } }
    var navigating by remember { mutableStateOf(false) }

    // v2.5.6：触底自动加载更多（保留 footer 手动按钮兜底）；
    // 防重入由 VM.loadMore 的 _loadingMore 承担，这里只负责"快到底就喊一声"。
    val nearBottom by remember {
        derivedStateOf {
            val last = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val total = gridState.layoutInfo.totalItemsCount
            total > 0 && last >= total - 6
        }
    }
    LaunchedEffect(nearBottom) {
        if (nearBottom && hasMore) vm.loadMore()
    }

    DisposableEffect(gridState) {
        onDispose {
            vm.saveScroll(gridState.firstVisibleItemIndex, gridState.firstVisibleItemScrollOffset)
        }
    }

    // 带参进来（详情页点作者/标签等）：自动填词并搜索
    LaunchedEffect(initialQuery, initialMode) {
        // v1.2.2：不再限制 `initialMode == "keyword"`。
        // 此前 author / tags 进来的关键词被直接丢弃（DiscoverScreen 还先把它置成了 null），
        // 于是「详情页点作者 / 点标签搜索」点了完全没反应。
        // Python 侧本就支持 keyword / author / tags / jmid，这里按传入 mode 原样搜索即可。
        if (!initialQuery.isNullOrBlank()) {
            vm.setKeyword(initialQuery)
            // v1.3.1：onSearch() 内部已调用 search() 真正发起抓取，
            // 此处不再重复调 search(initialQuery, initialMode)，否则会连发两次请求。
            vm.onSearch()
            gridState.requestScrollToItem(0)
        }
    }

    // ── v1.28.0：顶部区域整体重做（iOS 风格）─────────────────────────
    // 用户原话（这条需求曾因进程崩溃丢失，现已落盘 docs/需求/20261016_首页改版.md）：
    //   「加上分类搜索功能…咱们搞成一行，最新/最多喜欢/总排名/月排名/周排名等搞成
    //     一个小按钮放这一行最右边，搞成点一下就向下展开那种」
    //   「别再搞点搜索就蓝边的那种垃圾动画了…无感式跟界面融一起的设计很 ios」
    //   「分类栏分两种设置可改：①随搜索栏一起收拉 ②跟漫画一样常驻」
    //
    // 结构：
    //   [可收放区] iOS 胶囊搜索栏
    //              └─（mode=scroll 时）分类行：一行 = chips + 最右「排序」小按钮
    //                                    └─ 排序面板（点按钮向下展开）
    //   [常驻区]   （mode=stay 时）分类行 + 排序面板
    //   [内容]     结果网格
    //
    // 为什么这里能用**高度动画**收放（而底栏当年不行）：
    //   顶栏收起后下方网格是 weight(1f) 会自动填满，视觉上就是"内容长大一格"；
    //   不存在底栏那种「点击区被压成 0 却还停在原位」的问题（v1.27.0 的坑）。
    //
    // ⚠️ 分类行里 LazyRow 必须显式给 height —— 在 Row 中即使给了 weight(1f)，
    //    不给高度也会被量满并可能盖住兄弟节点吃掉点击（v1.27.0 搜索框 bug 同源）。
    val catInCollapsible = categoryBarMode != "stay"
    // v1.28.1：排序枚举按知识库 `CategoryGroups.kt` 的注释修正。
    // 关键认知：**月/周排名不是独立的 order 值**，而是 `order=mv` + `time=m/w`。
    //   mr=最新 / tf=最多爱心（界面叫"最多喜欢"） / mv=总排名
    //   v1.28.0 我猜的 md / mv_m / mv_w **全是无效值**。
    val sortOpts = listOf(
        SortOpt("mr", "a", "最新"),
        SortOpt("tf", "a", "最多喜欢"),
        SortOpt("mv", "a", "总排名"),
        SortOpt("mv", "m", "月排名"),
        SortOpt("mv", "w", "周排名"),
    )
    val curSort = sortOpts.firstOrNull { it.order == orderBy && it.time == time }
        ?: sortOpts.first()
    val sortLabel = curSort.label

    // ── v2.0.3：搜索栏常驻（用户反馈「搜索藏在右上角图标里」不直观）──────
    // 标题行只留「首页 + 下载」，下方固定一条搜索栏；点输入框即聚焦并下拉搜索历史。
    // 系统返回键：面板开着先收面板，否则交给系统。
    var panelOpen by remember { mutableStateOf(false) }
    BackHandler(enabled = panelOpen) { panelOpen = false }

    // v2.0.8：搜索框 40dp（更扁、圆角 16dp 的圆角矩形，对齐参考的 OutlinedTextField 形状）；
    // 标题行 48dp，整体再上移；分类行 32dp。
    val HEADER_ROW = 56f
    val CAT_ROW = 40f
    val PANEL_ROW = 40f
    val density = LocalDensity.current
    // v2.0.8：底栏玻璃要透出内容，网格底部留出栏高（内容从栏后滚过）。
    val bottomInset = LocalBottomBarInset.current

    // 统一动作：用关键词发起一次搜索 + 收键盘 + 回到顶部
    val runSearch: (String) -> Unit = { kw ->
        vm.setKeyword(kw)
        vm.onSearch()
        pendingHide = true
        hideIme()
        panelOpen = false      // v1.32.0：开始搜索即收起历史面板（可留在搜索模式）
        scope.launch { gridState.requestScrollToItem(0) }
    }

    // 选排序：写入 order + time，然后重新搜（已搜过且有词才重搜）
    val applySort: (SortOpt) -> Unit = { opt ->
        vm.setSortOptionsExpanded(false)
        if (opt.order != orderBy || opt.time != time) {
            vm.setOrderBy(opt.order)
            vm.setTime(opt.time)
            if (searched && keyword.isNotBlank()) {
                vm.onSearch()
                scope.launch { gridState.requestScrollToItem(0) }
            }
        }
    }

    // ── v2.0.8：头部改成覆盖层，和网格互不影响 ─────────────────────
    // 头部不再自己跟滚动偏移，而是复用底栏的 collapse 进度（同一阈值、同一段动画）：
    // 上推收起 / 下拉拉出，完全跟导航一致；收起时网格整体上移同样距离，
    // 漫画填满顶部，不会在头部下面留一条空白。
    val headerOverlayDp = HEADER_ROW +
        if (catInCollapsible) CAT_ROW + (if (sortOptionsExpanded) PANEL_ROW else 0f) else 0f
    val headerOverlayPx = with(density) { headerOverlayDp.dp.toPx() }
    // v2.0.8：头部要能一直滑出**屏幕最顶部**（越过状态栏/摄像头），
    // 所以覆盖层容器从屏幕 y=0 开始，内容再自行 pad 下状态栏高度。
    val statusBarDp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val statusBarPx = with(density) { statusBarDp.toPx() }
    val collapseState = LocalBarCollapseProgress.current

    Column(
        modifier = Modifier
            .padding(padding)
            .fillMaxSize()
    ) {
        // ② 常驻分类栏（mode=stay）：保持在网格上方，不参与收放
        if (!catInCollapsible) {
            CategoryFilterRow(
                categories = homeCategories,
                keyword = keyword,
                onPick = { cat ->
                    if (cat.isBlank()) vm.setKeyword("")
                    else if (keyword.trim() != cat) runSearch(cat)
                },
                sortLabel = sortLabel,
                sortOpen = sortOptionsExpanded,
                onToggleSort = { vm.setSortOptionsExpanded(!sortOptionsExpanded) },
                onOpenCategories = { nav.navigate(Routes.CATEGORY) },
                modifier = Modifier.padding(horizontal = JmSpace.pageEdge)
            )
            if (sortOptionsExpanded) {
                SortPanel(
                    options = sortOpts,
                    current = curSort,
                    onPick = { applySort(it) },
                    modifier = Modifier.padding(horizontal = JmSpace.pageEdge)
                )
            }
        }

        // ── v1.32.0：内容区 + 毛玻璃搜索历史面板 ─────────────────────────
        // v1.33.0：毛玻璃范围修正（用户反馈「模糊是只有历史记录的那个框是模糊的」）。
        //   此前：整块内容层全屏模糊 + scrim 压暗 —— 糊了一整屏。
        //   现在：内容层**始终清晰**（仅记录到 contentLayer 备用），模糊只发生在
        //         历史面板自身矩形内（面板 = 真毛玻璃，背后内容糊、面板外不糊）。
        val historyAgg by vm.recentSearches.collectAsState()
        val historyTerms = remember(historyAgg) {
            historyAgg.map { it.content.trim() }.filter { it.isNotBlank() }.distinct()
        }
        // v2.5.6：长按屏蔽后列表灰显/隐藏数据源
        val grayedIds by vm.grayedIds.collectAsState()
        // v2.5.6：已隐藏历史（软删除还原区数据源）
        val hiddenHistoryAgg by vm.hiddenHistory.collectAsState()
        val hiddenAggFor: (String) -> SearchHistoryAgg? = { term ->
            hiddenHistoryAgg.firstOrNull { it.content.trim() == term }
        }
        val blurContent = panelOpen
        val apiSupportsBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        val contentLayer = rememberGraphicsLayer()
        Box(Modifier.fillMaxWidth().weight(1f)) {
            // 内容层：始终按原样清晰绘制；面板打开时额外 record 进 graphicsLayer，
            // 供历史面板在其自身矩形内做局部毛玻璃（见 SearchHistoryPanel）
            Box(
                Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        if (blurContent && apiSupportsBlur) {
                            contentLayer.record { this@drawWithContent.drawContent() }
                            drawLayer(contentLayer)
                        } else {
                            drawContent()
                        }
                    }
            ) {
                // v2.1.6：什么都没干的时候，首页直接铺一屏推荐 ——
                // 数据是磁盘快照（首帧就有），后台再静默换新。
                if (!searched) {
                    if (discover.isNotEmpty()) {
                        Box(Modifier.fillMaxSize()) {
                            ComicGrid(
                                books = discover,
                                onBookClick = { book ->
                                    if (!navigating) {
                                        navigating = true
                                        scope.launch {
                                            try {
                                                val r = vm.openRouteFor(book)
                                                if (r != null) nav.navigate(r) { launchSingleTop = true }
                                                else Toast.makeText(nav.context, "获取章节失败，请稍后重试", Toast.LENGTH_SHORT).show()
                                            } finally {
                                                navigating = false
                                            }
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxSize(),
                                state = gridState,
                                columns = gridColumns,
                                cardStyle = cardStyle,
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                    start = JmSpace.pageEdge,
                                    end = JmSpace.pageEdge,
                                    top = statusBarDp + headerOverlayDp.dp + 16.dp,
                                    bottom = bottomInset
                                ),
                                entrance = true,
                                onDownload = { vm.download(it) },
                                downloadingIds = downloadingIds,
                                downloadedIds = downloadedIds
                            )
                        }
                    }
                } else when (val s = state) {
                    // v2.0.8：转圈换成封面骨架屏 —— 位置在展开头部下方，
                    // 用户搜索时一眼能看到，也不再是机械打转的圈。
                    UiState.Loading -> SearchSkeleton(topPadding = statusBarDp + headerOverlayDp.dp)
                    // 视觉规范 S15：错误态换 ErrorState + 重试（重调 vm.onSearch()）
                    is UiState.Error -> ErrorState(
                        message = "错误: ${s.message}",
                        onRetry = { vm.onSearch() }
                    )
                    // 视觉规范 S16：搜到 0 条时此前整块空白（footer 因 isNotEmpty 不渲染）→ 补空结果态
                    is UiState.Success -> if (s.data.isEmpty()) {
                        EmptyState(
                            icon = Icons.Filled.Search,
                            title = "没有找到“$keyword”相关结果",
                            hint = "换个关键词试试",
                        )
                    } else Box(Modifier.fillMaxSize()) {
                ComicGrid(
                    books = s.data,
                    onBookClick = { book ->
                        if (!navigating) {
                            navigating = true
                            scope.launch {
                                try {
                                    val r = vm.openRouteFor(book)
                                    if (r != null) nav.navigate(r) { launchSingleTop = true }
                                    else Toast.makeText(nav.context, "获取章节失败，请稍后重试", Toast.LENGTH_SHORT).show()
                                } finally {
                                    navigating = false
                                }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                    state = gridState,
                    columns = gridColumns,
                    cardStyle = cardStyle,
                    // v2.1.5：网格顶部留白**固定**为「状态栏 + 头部高度 + 16dp」，
                    // 不跟 collapse 进度联动 —— v2.1.4 曾写成 (1 - collapseState)，
                    // 结果留白随滚动实时变化、网格重新布局，观感是「封面被头部拖着一起走」。
                    // contentPadding 属于可滚动内容：静止时避开头部，滑动后随内容滚出屏幕，
                    // 不会留下永久空白。
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        start = JmSpace.pageEdge,
                        end = JmSpace.pageEdge,
                        top = statusBarDp + headerOverlayDp.dp + 16.dp,
                        bottom = bottomInset
                    ),
                    // 动效规范 §2.7③：搜索结果网格打开条目进场
                    entrance = true,
                    onDownload = { vm.download(it) },
                    // v2.5.6：长按封面 = 屏蔽/取消屏蔽；被屏蔽条目按设置灰显/隐藏
                    onBookLongClick = { book ->
                        vm.toggleBlocked(book)
                        Toast.makeText(
                            nav.context,
                            if (vm.isBlocked(book.id)) "已解除屏蔽" else "已屏蔽该漫画",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    grayedIds = grayedIds,
                    downloadingIds = downloadingIds,
                    downloadedIds = downloadedIds,
                    footer = {
                        if (s.data.isNotEmpty()) {
                            if (hasMore) {
                                // 视觉规范 S17：主色实心 Button → FilledTonalButton（主色每屏 ≤3 处）
                                FilledTonalButton(
                                    onClick = { vm.loadMore() },
                                    modifier = Modifier.fillMaxWidth().height(JmSpace.buttonH)
                                ) {
                                    Text("加载更多")
                                }
                            } else {
                                Text(
                                    "已到底 · 共 ${s.data.size} 部",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    // 20261019 规范 §1.1⑤：footer 间距 12 → 16（对齐参考结尾行密度）
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)
                                )
                            }
                        }
                    }
                )
                // 20261019 规范 §1.8：搜索结果网格挂回顶按钮（右下 16dp）
                BackToTopButton(
                    visible = showBackTop,
                    onClick = { scope.launch { gridState.scrollToItem(0) } },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(16.dp)
                )
            }
                }
            }
            // 面板打开时：点面板外任意处收起面板（留在搜索模式）
            if (blurContent) {
                Box(
                    Modifier
                        .matchParentSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { panelOpen = false }
                )
            }
            // 动效规范 §2.3：搜索历史面板**瞬时**呈现（点搜索即出，无 200ms 展开动画）。
            // 原 AnimatedVisibility(expandVertically + fadeIn / shrinkVertically + fadeOut) 已删除；
            // 其 align(TopCenter) 与 padding(top=8dp) 移到面板自身的 modifier 上。
            if (blurContent) {
                SearchHistoryPanel(
                    terms = historyTerms,
                    onPick = { runSearch(it) },
                    // v2.5.6：历史软删除还原区（隐藏 / 还原 / 彻底清空）
                    hiddenTerms = hiddenHistoryAgg.map { it.content.trim() }.filter { it.isNotBlank() }.distinct(),
                    onHide = { term ->
                        val agg = hiddenAggFor(term)
                        if (agg != null) vm.hideSearchTerm(agg.type, agg.content)
                    },
                    onRestore = { term ->
                        val agg = hiddenAggFor(term)
                        if (agg != null) vm.restoreSearchTerm(agg.type, agg.content)
                    },
                    onPurge = { vm.purgeHiddenHistory() },
                    onClear = { vm.clearSearchHistory() },
                    // v1.33.0：面板在其自身矩形内对这份内容层做局部毛玻璃
                    blurSource = contentLayer,
                    // 内容区从屏幕顶部开始，历史面板落在头部玻璃层下方
                    topOffset = statusBarDp + headerOverlayDp.dp + 8.dp,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = statusBarDp + headerOverlayDp.dp + 8.dp)
                        .testTag("screen_home_panel_history"),
                )
            }
            // ① 头部：浮在网格之上，按底栏 collapse 同步滑出屏幕顶部。
            // 网格不做任何布局位移/顶部 padding —— 封面不会被头部带走；
            // 头部是半透明玻璃，漫画从它后面滚过，收起后直接露出来。
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .height(statusBarDp + headerOverlayDp.dp)
                    .clipToBounds()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .offset {
                            IntOffset(
                                0,
                                -((statusBarPx + headerOverlayPx) * collapseState.value).roundToInt()
                            )
                        }
                        .background(MaterialTheme.colorScheme.background.copy(alpha = 0.97f))
                        .padding(top = statusBarDp)
                        .padding(horizontal = JmSpace.pageEdge)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(HEADER_ROW.dp)
                            .testTag("screen_home_title_row"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IosSearchField(
                            value = keyword,
                            onValueChange = { vm.setKeyword(it) },
                            onSearch = { kw ->
                                val t = kw.trim()
                                if (t.isNotBlank()) runSearch(t)
                            },
                            onFocusChange = { focused -> if (focused) panelOpen = true },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("screen_home_search_header"),
                        )
                        Spacer(Modifier.width(4.dp))
                        IconButton(
                            onClick = { nav.navigate(Routes.DOWNLOADS) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("screen_home_btn_download")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Download,
                                contentDescription = "下载",
                                modifier = Modifier.size(24.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (catInCollapsible) {
                        CategoryFilterRow(
                            categories = homeCategories,
                            keyword = keyword,
                            onPick = { cat ->
                                if (cat.isBlank()) vm.setKeyword("")   // 「全部」= 清空筛选
                                else if (keyword.trim() != cat) runSearch(cat)
                            },
                            sortLabel = sortLabel,
                            sortOpen = sortOptionsExpanded,
                            onToggleSort = { vm.setSortOptionsExpanded(!sortOptionsExpanded) },
                            onOpenCategories = { nav.navigate(Routes.CATEGORY) },
                        )
                        if (sortOptionsExpanded) {
                            SortPanel(
                                options = sortOpts,
                                current = curSort,
                                onPick = { applySort(it) },
                            )
                        }
                    }
                }
            }
        }
    }
}
