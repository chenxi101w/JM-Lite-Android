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
    val HEADER_ROW = 48f
    val CAT_ROW = 32f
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
            )
            if (sortOptionsExpanded) {
                SortPanel(
                    options = sortOpts,
                    current = curSort,
                    onPick = { applySort(it) },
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
                // v2.0.8：未搜索时不渲染任何引导空态 —— 去掉大搜索图标、
                // 「输入关键词开始搜索」和「支持关键词 / 作者 / 标签 / JM 号」，
                // 直接留页面背景（用户明确要求全部删掉）。
                if (searched) when (val s = state) {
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
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        bottom = bottomInset
                    ),
                    // 动效规范 §2.7③：搜索结果网格打开条目进场
                    entrance = true,
                    onDownload = { vm.download(it) },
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
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
                                    MaterialTheme.colorScheme.surface.copy(alpha = 0.55f)
                                )
                            )
                        )
                        .padding(top = statusBarDp)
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

/**
 * v2.0.8：搜索中的封面骨架屏（替代转圈）。
 *
 * 两列 × 三行占位卡，整体做 0.32→0.78 的呼吸透明度；位置在展开头部下方，
 * 用户点搜索后立刻能在内容区看到，不再是一个藏在头部后面的小转圈。
 */
@Composable
private fun SearchSkeleton(topPadding: Dp) {
    val cs = MaterialTheme.colorScheme
    val transition = rememberInfiniteTransition(label = "search_skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.32f,
        targetValue = 0.78f,
        animationSpec = infiniteRepeatable(
            tween(820, easing = FastOutSlowInEasing),
            RepeatMode.Reverse
        ),
        label = "skeleton_alpha"
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = topPadding + 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        repeat(3) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                repeat(2) {
                    Column(Modifier.weight(1f)) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .aspectRatio(0.75f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(cs.surfaceVariant.copy(alpha = alpha))
                        )
                        Box(
                            Modifier
                                .padding(top = 8.dp)
                                .fillMaxWidth(0.82f)
                                .height(14.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(cs.surfaceVariant.copy(alpha = alpha))
                        )
                        Box(
                            Modifier
                                .padding(top = 6.dp)
                                .fillMaxWidth(0.5f)
                                .height(11.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(cs.surfaceVariant.copy(alpha = alpha))
                        )
                    }
                }
            }
        }
    }
}

/**
 * 搜索栏（v2.0.7，照知识库 `HomeScreen.SearchBarHeader`）。
 *
 * 知识库用的是 `OutlinedTextField`：高 56dp、圆角 24dp、1dp 描边、
 * 聚焦时描边变 primary、右侧 trailing 搜索图标（primary 色）、占位文案
 * 「搜索漫画名称 / 作者 / 标签」。这里继续用 [BasicTextField] 自绘，只是把
 * 外观对齐参考：**描边 + 24dp 圆角 + 右侧 primary 搜索图标**，高度固定 56dp。
 * 描边颜色直接跟随焦点切换（不做宽度动画，避免焦点时「啪」地变粗）。
 */
@Composable
private fun IosSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    onSearch: (String) -> Unit,
    modifier: Modifier = Modifier,
    onFocusChange: (Boolean) -> Unit = {},
) {
    // 高度由外层 Box(40dp) 决定，BasicTextField(fillMaxSize) 填满，避免塌成文本高度。
    var focused by remember { mutableStateOf(false) }
    val borderColor = if (focused) MaterialTheme.colorScheme.primary
    else MaterialTheme.colorScheme.outlineVariant
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(
                // v2.0.8：上亮下透的玻璃渐变，比纯白填充更有质感
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                        MaterialTheme.colorScheme.surface.copy(alpha = 0.62f)
                    )
                )
            )
            .border(1.dp, borderColor, RoundedCornerShape(16.dp))
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
                .onFocusChanged {
                    focused = it.isFocused
                    onFocusChange(it.isFocused)
                },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurface
            ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearch(value) }),
            decorationBox = { inner ->
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (value.isEmpty()) {
                            Text(
                                "搜索漫画名称 / 作者 / 标签",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            )
                        }
                        inner()
                    }
                    // 视觉规范 S9/P3 + 动效规范 §2.4：热区 16→32dp，按下 tint alpha 0.7→0.5
                    if (value.isNotEmpty()) {
                        val clearInteraction = remember { MutableInteractionSource() }
                        val clearPressed by clearInteraction.collectIsPressedAsState()
                        val clearTintAlpha by animateFloatAsState(
                            targetValue = if (clearPressed) 0.5f else 0.7f,
                            animationSpec = jmTween(JmMotion.PRESS),
                            label = "clearPress"
                        )
                        Box(
                            modifier = Modifier
                                .size(32.dp)                                // S9：热区 16→32
                                .clickable(
                                    interactionSource = clearInteraction,
                                    indication = null,
                                ) { onValueChange("") },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "清空",
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = clearTintAlpha),
                            )
                        }
                    }
                    // 对齐参考 SearchBarHeader：右侧 trailing 搜索图标（IconButton 40dp 热区 / 24dp 图标 / primary 色）
                    IconButton(
                        onClick = { onSearch(value) },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = "搜索",
                            modifier = Modifier.size(24.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            },
        )
    }
}

/**
 * v1.32.0：搜索历史面板（覆盖在内容层之上，非流内区块）。
 * v1.33.0：毛玻璃改为**局部**——只模糊面板自身矩形背后的内容：
 *   API 31+：面板 drawWithContent 里把 [blurSource]（内容层的清晰快照）以
 *            RenderEffect 模糊后画进面板矩形（上移 8dp 对齐 padding(top)），
 *            再叠 surface@60% 半透明底 —— 面板 = 真毛玻璃，面板外内容清晰不糊；
 *   API <31：无 RenderEffect，降级 surface@85%（不模糊，仅半透）。
 * 高度自适应内容：历史来自 vm.recentSearches 聚合流（上限 10 条），空态一行提示。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchHistoryPanel(
    terms: List<String>,
    onPick: (String) -> Unit,
    modifier: Modifier = Modifier,
    blurSource: androidx.compose.ui.graphics.layer.GraphicsLayer? = null,
    topOffset: androidx.compose.ui.unit.Dp = 8.dp,
) {
    val cs = MaterialTheme.colorScheme
    val apiSupportsBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    // 面板专属模糊层：renderEffect 挂在它身上，drawLayer 时才真正模糊
    val blurLayer = if (apiSupportsBlur && blurSource != null) rememberGraphicsLayer() else null
    if (blurLayer != null) {
        LaunchedEffect(blurLayer) {
            // compileSdk 34：createBlurEffect 的第三参是 Shader.TileMode（EdgeMode 重载 API 35+）
            blurLayer.renderEffect = android.graphics.RenderEffect
                .createBlurEffect(20f, 20f, android.graphics.Shader.TileMode.CLAMP)
                .asComposeRenderEffect()
        }
    }
    // 面板左上角在内容层坐标系里的偏移：调用处 padding(top = topOffset)
    val topPadPx = with(LocalDensity.current) { topOffset.toPx() }
    val bgAlpha = if (apiSupportsBlur) 0.60f else 0.85f
    Column(
        modifier = modifier
            .fillMaxWidth()
            // clip 在 drawWithContent 外侧 → 模糊层与背景一起被裁成圆角
            .clip(RoundedCornerShape(16.dp))
            .drawWithContent {
                if (blurLayer != null && blurSource != null) {
                    // 把「面板矩形对应位置的背后内容」以模糊形式画进来：
                    // contentLayer 原点 = 内容层左上角，面板在其下方 8dp → 上移对齐
                    blurLayer.record(
                        IntSize(size.width.roundToInt(), size.height.roundToInt())
                    ) {
                        translate(left = 0f, top = -topPadPx) { drawLayer(blurSource) }
                    }
                    drawLayer(blurLayer)
                }
                // 半透明底 + 描边 + 面板内容
                drawContent()
            }
            .background(cs.surface.copy(alpha = bgAlpha))
            .border(1.dp, cs.outlineVariant, RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Text(
            "搜索历史",
            style = MaterialTheme.typography.labelLarge,
            color = cs.onSurface,
        )
        if (terms.isEmpty()) {
            Text(
                "暂无搜索历史",
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant,
                modifier = Modifier.padding(top = 12.dp),
            )
        } else {
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                terms.forEach { term ->
                    JmChip(term, selected = false) { onPick(term) }
                }
            }
        }
    }
}

/**
 * 分类行：**只有一行** = 分类 chip（横向滚动） + 最右侧「排序」小按钮。
 * 用户要求把「最新/最多喜欢/总排名/月排名/周排名」收进这一行最右边的小按钮里，
 * 点一下**向下展开**（展开由调用方的 [SortPanel] + 高度动画完成）。
 */
@Composable
private fun CategoryFilterRow(
    categories: List<String>,
    keyword: String,
    onPick: (String) -> Unit,
    sortLabel: String,
    sortOpen: Boolean,
    onToggleSort: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(32.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // ⚠️ 显式 height：Row 内的 LazyRow 不给高度会被量满并吃掉兄弟节点点击
        LazyRow(
            modifier = Modifier
                .weight(1f)
                .height(32.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 「全部」= 不过滤。「推荐」默认列表待接口支持（用户说"这个以后再说"）
            // 视觉规范 S10：IosChip 迁出为 JmChip（ui/components/JmChip.kt）
            item { JmChip("全部", selected = keyword.isBlank()) { onPick("") } }
            items(categories.size) { i ->
                val cat = categories[i]
                JmChip(cat, selected = keyword.trim() == cat) { onPick(cat) }
            }
        }
        SortButton(sortLabel, sortOpen, onToggleSort)
    }
}

/** iOS 风胶囊 chip：已迁出为 [com.example.jmreader.ui.components.JmChip]（视觉规范 S10），此处保留排序面板引用。 */

/** 最右侧的「排序」小按钮：显示当前排序 + 箭头，点一下切换展开。 */
@Composable
private fun SortButton(label: String, open: Boolean, onClick: () -> Unit) {
    // 动效规范 §2.5（含视觉规范 S11/S12/S13/S14 合并，同一处代码只碰这一次）：
    // 去 ripple，换 JmChip 同款 scale 0.96 / 120ms；箭头改单图标旋转 180° 替代图标硬切。
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = jmTween(JmMotion.SCALE),
        label = "sortPress"
    )
    val arrowRotation by animateFloatAsState(
        targetValue = if (open) 180f else 0f,
        animationSpec = jmTween(150, JmMotion.EaseDecel),
        label = "sortArrow"
    )
    Row(
        modifier = Modifier
            // v2.0.3：去掉胶囊底色 —— 之前和分类 chip 长得一模一样，用户分不清哪个是分类、哪个是排序。
            // 现在只是一段「最新 ∨」文字按钮，右缘仍对齐页面 20dp 边距。
            .padding(start = JmSpace.sm)
            .height(32.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(4.dp))                       // S12：3→4
        Icon(
            imageVector = Icons.Filled.KeyboardArrowDown,  // 单图标 + 旋转，替代上下两张切换
            contentDescription = null,
            modifier = Modifier
                .size(16.dp)                               // S13：15→16
                .graphicsLayer { rotationZ = arrowRotation },
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 向下展开的排序面板（横向可滚，避免小屏挤爆）。 */
@Composable
private fun SortPanel(
    options: List<SortOpt>,
    current: SortOpt,
    onPick: (SortOpt) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(end = JmSpace.sm),
    ) {
        items(options.size) { i ->
            val opt = options[i]
            JmChip(opt.label, selected = current == opt) { onPick(opt) }
        }
    }
}

/** 排序项：界面名称 + 接口 order/time。月/周排名靠 time 区分（order 都是 mv）。 */
private data class SortOpt(val order: String, val time: String, val label: String)
