package com.example.jmreader.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.launch
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavController
import com.example.jmreader.ui.theme.JmMotion
import com.example.jmreader.ui.theme.motionDuration
import kotlin.math.roundToInt

// ─────────────────────────────────────────────────────────────
// 全局「显示提示说明」开关（v5.0.12 起）
// ─────────────────────────────────────────────────────────────
val LocalShowHints = compositionLocalOf { true }

object ShowHintsState {
    var enabled by mutableStateOf(true)
}

/**
 * v2.0.4：顶部头部与底部导航共享的收放进度（0 = 展开，1 = 收起）。
 *
 * 传的是 `State` 而不是 Float：页面在**布局阶段**读取它来算高度，
 * 这样收放动画每帧只触发 layout、不触发整页重组（否则 978 行的搜索页每帧重组必然掉帧）。
 */
val LocalBarCollapseProgress = compositionLocalOf<androidx.compose.runtime.State<Float>> {
    androidx.compose.runtime.mutableStateOf(0f)
}

/**
 * v6.0.0 MD3 一级页面通用骨架：
 *  - TopAppBar 大标题 + 品牌感（与搜索页 SearchBar 形成对照）
 *  - NavigationBar 含 tonalElevation（MD3 规范：3.dp）+ 窗口 insets 自动内边距
 *  - 全屏 edge-to-edge：contentWindowInsets 设为 0，内容自行使用 padding 避开系统栏
 *  - topBarActions 注入（页面专属按钮如分类管理），放 TopAppBar actions 槽
 *  - v1.32.0：删除可拖动下载悬浮球（下载入口改到首页标题行右侧图标，见 SearchScreen.kt）
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScaffold(
    currentRoute: String,
    nav: NavController,
    topBarTitle: @Composable () -> Unit = { Text("JM 漫画") },
    topBarActions: @Composable RowScope.() -> Unit = {},
    showTopBar: Boolean = false,
    /**
     * v1.32.0：默认**空**。可拖动下载悬浮球已删除（下载入口迁到首页标题行右侧
     * 的下载图标）。保留此参数以兼容 DownloadsScreen / SettingsScreen 的既有传参。
     */
    fab: @Composable () -> Unit = {},
    content: @Composable (padding: androidx.compose.foundation.layout.PaddingValues) -> Unit
) {
    // v2.0.4：所有带底栏的一级页都允许收放（首页 / 书架 / 设置），不再只在首页和书架生效。
    val barCollapsible = currentRoute == Routes.LIBRARY || currentRoute == Routes.SEARCH ||
        currentRoute == Routes.SETTINGS
    // 动效规范：收放时长同样走 motionDuration —— 系统「关闭动画」时归零。
    // ⚠️ 组合期取好 context：animateTo 的回调不在 Composable 作用域内执行。
    val barCtx = androidx.compose.ui.platform.LocalContext.current
    /**
     * v2.0.4：顶部头部与底部导航**共用一份收放进度**（0=展开，1=收起）。
     * 之前两处各写一套 NestedScrollConnection、阈值还不同（搜索 6px / 底栏 48px），
     * 手指一动顶部收了、底栏不动，手感必然割裂。
     */
    val collapse = remember { Animatable(0f) }
    val collapseDir = remember { mutableIntStateOf(0) }
    val outerScope = rememberCoroutineScope()
    /**
     * v2.0.5：导航完全收起后释放底部留白，让漫画区域铺满整屏。
     * 用 derivedStateOf 只在「跨过 99.5%」时翻转一次，避免收放动画每帧触发整页重组。
     */
    val navFullyHidden by remember {
        androidx.compose.runtime.derivedStateOf { collapse.value > 0.995f }
    }
    // 「刚进去时是拉起的」：切页（含 Tab 切换）一律复位成完全可见
    LaunchedEffect(currentRoute) {
        collapse.snapTo(0f)
        collapseDir.intValue = 0
    }
    // v2.0.7：底栏占位总高 = 52dp 栏 + 系统导航栏 inset（与 CompactTabBar 内部一致）。
    val tabBarHeight = 52.dp
    val navBarsOuter = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val tabBarTotal = tabBarHeight + navBarsOuter
    val densityOuter = androidx.compose.ui.platform.LocalDensity.current
    val tabBarTotalPx = with(densityOuter) { tabBarTotal.roundToPx() }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        // 关键：edge-to-edge。默认 contentWindowInsets 会加 systemBars padding，
        // 设为 0 让内容延伸到系统栏下方，由页面自己通过 padding 处理避让
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            if (showTopBar) {
                // v7.0.4：标题栏内容区压缩到 48dp（M3 默认 64dp），
                // 消除「标题 ↔ 下方内容」之间的大段留白。TopAppBar 自带 statusBars
                // insets 会把它撑到 64dp+状态栏，这里改由外层 Column 手动补状态栏，
                // TopAppBar 内部 windowInsets 置 0 —— 其内部 Row 固定 64dp 会向下溢出，
                // 但标题/操作按钮实际内容只占中间 ~44dp，完全落在 48dp 可视区内，无裁剪。
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.statusBars)
                ) {
                    Surface(
                        color = Color.Transparent,
                        modifier = Modifier.height(48.dp)
                    ) {
                        TopAppBar(
                            title = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically
                                ) { topBarTitle() }
                            },
                            actions = topBarActions,
                            windowInsets = WindowInsets(0, 0, 0, 0),
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = Color.Transparent,
                                scrolledContainerColor = MaterialTheme.colorScheme
                                    .surfaceColorAtElevation(2.dp),
                                titleContentColor = MaterialTheme.colorScheme.onBackground,
                                actionIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                    }
                }
            }
        },
        // v1.27.1：底栏**不再走 bottomBar 槽位**。
        // 原因：槽位高度一变，Scaffold 就把 content 的 padding 一起改 → 内容跳动；
        // 而且「高度压 0」会让点击区消失。现在底栏改成内容层之上的**悬浮覆盖层**，
        // 由内容层用固定底部留白避让，收放只是水平滑动，不动任何布局尺寸。
        floatingActionButton = fab
    ) { padding ->
        // ── v2.0.5：顶部头部 + 底部导航统一收放（方向按真机反馈反转）───────
        // 真机实测：consumed.y > 0 时手指是「往下拉」，此时应**拉出**导航/搜索；
        //            consumed.y < 0 时手指往上推，应**收起**。
        // 阈值：拉出 20px / 收起 8px（收起更灵敏），过滤手抖。
        // 底部导航和 SearchScreen 头部共用同一个 collapse 进度，不再各判各的。
        val scrollConn = remember(barCollapsible, barCtx) {
            object : NestedScrollConnection {
                private var acc = 0f

                override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                    if (!barCollapsible) return Offset.Zero
                    acc += consumed.y
                    val target = when {
                        acc > 20f -> 0f   // 下拉 → 拉出
                        acc < -8f -> 1f   // 上推 → 收起
                        else -> return Offset.Zero
                    }
                    acc = 0f
                    android.util.Log.d(
                        "BarCollapse",
                        "dy=${consumed.y} → target=$target current=${collapse.value}"
                    )
                    if (collapse.value == target) return Offset.Zero
                    outerScope.launch {
                        collapse.animateTo(
                            target,
                            tween(
                                durationMillis = motionDuration(JmMotion.CONTENT, barCtx),
                                easing = JmMotion.EaseDecel
                            )
                        )
                    }
                    return Offset.Zero
                }
            }
        }
        // padding 来自 Scaffold：top = TopAppBar 高度（含状态栏）。
        // 由于我们设置了 contentWindowInsets=0，无 TopAppBar 时需自己补 statusBars.top，
        // 否则内容会顶到状态栏下面、最上面点不到。
        // v1.27.1：底部留白改成**自己算的 tabBarTotal** —— 底栏已不在 bottomBar 槽位，
        // Scaffold 给的 bottom padding 会是 0。这个值恒定，所以底栏滑动时内容不跳。
        val systemInsets = WindowInsets.systemBars.asPaddingValues()
        val merged = androidx.compose.foundation.layout.PaddingValues(
            start = padding.calculateStartPadding(LayoutDirection.Ltr) +
                systemInsets.calculateStartPadding(LayoutDirection.Ltr),
            top = padding.calculateTopPadding() +
                (if (!showTopBar) systemInsets.calculateTopPadding() else 0.dp),
            end = padding.calculateEndPadding(LayoutDirection.Ltr) +
                systemInsets.calculateEndPadding(LayoutDirection.Ltr),
            // 导航完全收起 → 不留底部空位，漫画区铺到屏幕底；展开时恢复避让。
            bottom = if (barCollapsible && navFullyHidden) 0.dp else tabBarTotal
        )
        Box(Modifier.fillMaxSize().nestedScroll(scrollConn)) {
            // v2.0.4：把「收起进度」下发给页面（SearchScreen 用它同步顶部头部高度）。
            CompositionLocalProvider(LocalBarCollapseProgress provides collapse.asState()) {
                Column(Modifier.fillMaxSize()) {
                    content(merged)
                }
            }
            // ── v1.27.1：底栏做悬浮覆盖层，整条上下平移实现收放 ──────────
            // 平移量 = tabBarTotalPx × 滑出度，1 时整条在屏幕外。
            // 平移不改变布局尺寸，所以不存在「被压扁点不了」的中间态；
            // 滑出屏幕后自然点不到（那是不可见，不是可点区域错乱）。
            CompactTabBar(
                currentRoute, nav,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .offset {
                        IntOffset(
                            0,
                            (tabBarTotalPx * (if (barCollapsible) collapse.value else 0f)).roundToInt()
                        )
                    }
            )
            // ── v1.32.0：可拖动下载悬浮球已删除 ──────────────────────────
            // 下载入口改为首页标题行右侧的下载图标（SearchScreen.kt 双状态头部）。
        }
    }
}

/** 当前路由的一级片段（去掉参数），用于高亮底部导航。 */
fun topLevelRouteOf(route: String?): String {
    return when {
        route == null -> ""
        route.startsWith("search") -> Routes.SEARCH
        route.startsWith("library") -> Routes.LIBRARY
        route.startsWith("settings") -> Routes.SETTINGS
        else -> route
    }
}

/**
 * 底部导航栏（v1.22.1 抽出；v1.27.2 按**录屏实测**重做为悬浮胶囊）。
 *
 * ── 尺寸来源 ───────────────────────────────────────────────────────
 * 参考实现被加固（`dev.mocika.shield`），源码拿不到，所以改成**从录屏里量**。
 * 用户录屏 576×1280 ↔ 真机 1080×2400（系数 0.625 px→dp，density=3）。实测：
 *
 * | 项 | 录屏像素 | 换算 |
 * |---|---|---|
 * | 胶囊高 | 89（y 1168..1256） | **56dp** |
 * | 左/右边距 | 21 | **13dp** |
 * | 距屏幕底 | 24 | **15dp**（浮在手势条上方） |
 * | 圆角半径 | 24 | **15dp**（圆角矩形，不是全圆角胶囊） |
 * | 图标 ink | 26×23 / 29×29 | **约 22~24dp** |
 * | 文字单字 | 15~17 | **约 11sp** |
 * | 图标↔文字间距 | 15 | **约 5dp** |
 * | 三项中心 | x=112/288/466 | 等宽各 110dp |
 *
 * ── 与 v1.27.0/1.27.1 的两处结构性修正 ─────────────────────────────
 *  1. **通栏 → 悬浮胶囊**。原来是 `fillMaxWidth` 的白条贴屏幕底；
 *     实测参考是**左右各留 15dp、大圆角、带阴影、浮在内容之上**的胶囊。
 *  2. **竖排 → 横排**。实测参考是「图标 + 文字横排」。
 *     （v1.27.0 我按「字比图标小」的诉求改成竖排，方向是错的 ——
 *      参考本来就是横排，字只是比图标小一号。）
 *
 * 配色也从「每个 Tab 一个渐变色」回到参考实现的**单色**：
 * 选中 = `onSurface`（近黑，SemiBold），未选中 = `onSurfaceVariant`（灰）。
 *
 * ── 收放 ───────────────────────────────────────────────────────
 * ⚠️ v1.27.0 用 `height(52dp × expand)` 把栏连**点击区**一起压成 0 高，
 * 用户反馈「把导航栏搞小的点不了」；v1.27.1 改成整条平移滑出，修好了。
 * 本版继续沿用**平移**：栏自身尺寸恒定，收起 = 平移出屏幕外。
 * 本组件不管收放，只暴露 [modifier]，由 [MainScaffold] 统一驱动。
 */
@Composable
fun CompactTabBar(
    currentRoute: String,
    nav: NavController,
    modifier: Modifier = Modifier,
) {
    // v2.0.7：按参考实现 `CompactBottomBar` 简化 —— 通栏 surface + 8dp 阴影，
    // 不再做玻璃胶囊 / 上缘高光 / 描边阶梯。栏高 52dp，图标 22dp + 12sp 文字横排。
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 8.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                // 先吃系统导航栏 inset，再固定 52dp 内容高度 —— 总高 = 52 + inset，
                // 与 Scaffold 里算的 tabBarTotal 完全一致（反过来写会把内容压扁）。
                .windowInsetsPadding(WindowInsets.navigationBars)
                .height(52.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (r in TopLevelRoute.values()) {
                val selected = currentRoute == r.route
                // 参考实现：选中 = primary（加粗），未选中 = onSurfaceVariant，无背景药丸
                val tint = if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,            // 保持无涟漪
                        ) {
                            if (!selected) {
                                val startDestination = nav.graph.findStartDestination()
                                val currentDestId = nav.currentDestination?.id
                                if (r.route == startDestination.route && currentDestId != startDestination.id) {
                                    // ── PART1 修复（v2.0.1）────────────────────────────────────
                                    // 实测矩阵（v2.0.0）：从叠加页（下载/详情）点「首页」(=起始目的地) 时，
                                    // navigate(start)+popUpTo(start)+launchSingleTop 会让 singleTop 复用
                                    // 栈底已有的起始页 entry，导致 NavHost 不重组、画面停在叠加页
                                    // （"点了没反应"，且会叠页）。直接 popBackStack 到起始目的地最稳：
                                    // 必定触发重组、回到首页，并一次性把栈上所有叠加页弹干净。
                                    // 搜索/书架/详情的 VM 已提升到 NavHost 作用域，数据不丢 = 页面记忆保留。
                                    val popped = nav.popBackStack(startDestination.id, inclusive = false)
                                    if (!popped) {
                                        // 兜底：起始页不在栈内（极端情况）才退回标准写法
                                        nav.navigate(r.route) {
                                            popUpTo(startDestination.id) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                } else {
                                    nav.navigate(r.route) {
                                        popUpTo(startDestination.id) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    // 横排：图标 + 文字（与参考实现一致）
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = if (selected) r.icon else r.iconIdle,
                            contentDescription = r.label,
                            tint = tint,
                            modifier = Modifier.size(22.dp),
                        )
                        Text(
                            text = r.label,
                            color = tint,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                }
            }
        }
    }
}
