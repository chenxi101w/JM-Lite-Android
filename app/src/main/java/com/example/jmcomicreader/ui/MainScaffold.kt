package com.example.jmreader.ui

import android.util.Log

import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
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
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import androidx.navigation.NavGraph.Companion.findStartDestination
import com.example.jmreader.ui.theme.JmMotion
import com.example.jmreader.ui.theme.NavStyleState
import com.example.jmreader.ui.theme.motionDuration
import kotlinx.coroutines.launch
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
 * v2.0.8：底栏占位高度下发给页面。
 *
 * 为了让底栏的「透明玻璃」真正透出后面的漫画封面，内容不再被容器高度裁掉，
 * 而是铺满整屏、由页面把它作为滚动内容的底部 padding（`contentPadding.bottom`）。
 * 这样卡片能从玻璃栏后面滚过去，半透明才有内容可透。
 */
val LocalBottomBarInset = compositionLocalOf<androidx.compose.ui.unit.Dp> { 0.dp }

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
    // v2.0.8：底栏完全收起后释放内容底部留白，避免列表末尾出现一大块空白。
    // 只翻转一次；且只改 contentPadding（不动 viewport），不会让封面位移。
    val navFullyHidden by remember {
        androidx.compose.runtime.derivedStateOf { collapse.value > 0.99f }
    }
    // 「刚进去时是拉起的」：切页（含 Tab 切换）一律复位成完全可见
    LaunchedEffect(currentRoute) {
        collapse.snapTo(0f)
        collapseDir.intValue = 0
    }
    // v2.0.8：底栏 = 悬浮胶囊 48dp + 底部安全距（8dp / 系统导航栏），
    // 内容底部留白与滑出距离都用这个总高。
    val tabBarHeight = 48.dp
    val navBarsOuter = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val tabBarTotal = tabBarHeight + maxOf(8.dp, navBarsOuter)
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
                            // v2.0.8：从 EaseDecel（起步就冲刺）换成标准缓动，
                            // 视觉上就是「跟着手指滑出去」，不会突然窜一下。
                            tween(
                                durationMillis = motionDuration(200, barCtx),
                                easing = JmMotion.EaseStandard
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
                (
                    // v2.0.8：搜索页头部自己处理状态栏（要能滑出屏幕最顶部），
                    // 这里不再重复加 status bar 高度；其他页面照旧。
                    if (!showTopBar && currentRoute != Routes.SEARCH)
                        systemInsets.calculateTopPadding()
                    else 0.dp
                    ),
            end = padding.calculateEndPadding(LayoutDirection.Ltr) +
                systemInsets.calculateEndPadding(LayoutDirection.Ltr),
            // v2.0.8：可收放页面的底部避让交给下面的 layout 修饰符连续收缩；
            // 不可收放页面仍在这里预留固定 tabBarTotal。
            bottom = if (barCollapsible) 0.dp else tabBarTotal
        )
        Box(Modifier.fillMaxSize().nestedScroll(scrollConn)) {
            // v2.0.4：把「收起进度」下发给页面（SearchScreen 用它同步顶部头部高度）。
            // v2.0.8：同时把底栏占位高度下发；内容铺满整屏、从玻璃栏后面滚过。
            CompositionLocalProvider(
                LocalBarCollapseProgress provides collapse.asState(),
                LocalBottomBarInset provides if (barCollapsible && !navFullyHidden) tabBarTotal else 0.dp
            ) {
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
 * 底部导航栏（v1.22.1 抽出；v1.27.2 按**知识库实测**重做为悬浮胶囊）。
 *
 * ── 尺寸来源 ───────────────────────────────────────────────────────
 * 知识库里只有实测尺寸记录，源码不可用，所以按**实测值**重做。
 * 知识库实测 576×1280 ↔ 真机 1080×2400（系数 0.625 px→dp，density=3）。
 *
 * | 项 | 实测像素 | 换算 |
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
 *     实测是**左右各留 15dp、大圆角、带阴影、浮在内容之上**的胶囊。
 *  2. **竖排 → 横排**。实测是「图标 + 文字横排」。
 *     （v1.27.0 我按「字比图标小」的诉求改成竖排，方向是错的 ——
 *      本来就是横排，字只是比图标小一号。）
 *
 * 配色也从「每个 Tab 一个渐变色」回到知识库的**单色**：
 * 选中 = `onSurface`（近黑，SemiBold），未选中 = `onSurfaceVariant`（灰）。
 *
 * ── 收放 ───────────────────────────────────────────────────────
 * ⚠️ v1.27.0 用 `height(52dp × expand)` 把栏连**点击区**一起压成 0 高，
 * 用户反馈「把导航栏搞小的点不了」；v1.27.1 改成整条平移滑出，修好了。
 * 本版继续沿用**平移**：栏自身尺寸恒定，收起 = 平移出屏幕外。
 * 本组件不管收放，只暴露 [modifier]，由 [MainScaffold] 统一驱动。
 */
// ─────────────────────────────────────────────────────────────
// 底部导航：48dp 悬浮玻璃胶囊 + 「滑动变阻器」滑块
// ─────────────────────────────────────────────────────────────

/** 浅色主题的三色强调色（首页紫 / 书架青 / 设置橙）。 */
private val TabAccentsLight = listOf(
    Color(0xFF6152E0),
    Color(0xFF00897B),
    Color(0xFFD97706)
)

/** 深色主题同色相提亮，保证深玻璃上仍然清晰。 */
private val TabAccentsDark = listOf(
    Color(0xFF9B8CFF),
    Color(0xFF2EE6C8),
    Color(0xFFFFB566)
)

/**
 * 一套导航皮肤 = 强调色 + 玻璃底色 + 彩色浸染 + 描边 + 未选中色。
 * 颜色全部从当前 MaterialTheme / 明暗模式推导，切主题时自动跟随。
 */
private data class NavSkin(
    val accents: List<Color>,
    val glassTop: Color,
    val glassBottom: Color,
    val tint: Brush?,
    val border: Color,
    val idleTint: Color,
)

private fun navSkin(style: String, cs: ColorScheme, dark: Boolean): NavSkin {
    val aurora = if (dark) TabAccentsDark else TabAccentsLight
    return when (style) {
        "frost" -> NavSkin(
            accents = if (dark) listOf(Color(0xFF7FB2FF), Color(0xFF67E8F9), Color(0xFFA5B4FC))
            else listOf(Color(0xFF2F6FDB), Color(0xFF0284C7), Color(0xFF4F46E5)),
            glassTop = if (dark) Color(0xFF1B2430).copy(alpha = 0.92f)
            else Color(0xFFF7FBFF).copy(alpha = 0.92f),
            glassBottom = if (dark) Color(0xFF111822).copy(alpha = 0.62f)
            else Color(0xFFEAF3FF).copy(alpha = 0.60f),
            tint = Brush.horizontalGradient(
                listOf(
                    Color(0xFF9CC8FF).copy(alpha = 0.03f),
                    Color(0xFF9CC8FF).copy(alpha = if (dark) 0.16f else 0.26f),
                    Color(0xFF9CC8FF).copy(alpha = 0.03f)
                )
            ),
            border = if (dark) Color.White.copy(alpha = 0.24f)
            else Color.White.copy(alpha = 0.85f),
            idleTint = cs.onSurfaceVariant.copy(alpha = 0.62f)
        )

        "neon" -> NavSkin(
            accents = listOf(Color(0xFF00E5FF), Color(0xFFFF4FD8), Color(0xFFB6FF3B)),
            glassTop = Color(0xFF160F26).copy(alpha = 0.94f),
            glassBottom = Color(0xFF0B0814).copy(alpha = 0.72f),
            tint = Brush.horizontalGradient(
                listOf(
                    Color(0xFF7A5CFF).copy(alpha = 0.06f),
                    Color(0xFF7A5CFF).copy(alpha = 0.26f),
                    Color(0xFF7A5CFF).copy(alpha = 0.06f)
                )
            ),
            border = Color.White.copy(alpha = 0.20f),
            idleTint = Color.White.copy(alpha = 0.58f)
        )

        "mono" -> NavSkin(
            accents = listOf(cs.onSurface, cs.onSurface, cs.onSurface),
            glassTop = cs.surface.copy(alpha = 0.90f),
            glassBottom = cs.surface.copy(alpha = 0.64f),
            tint = null,
            border = cs.outlineVariant.copy(alpha = 0.50f),
            idleTint = cs.onSurfaceVariant.copy(alpha = 0.62f)
        )

        else -> NavSkin( // aurora 极光彩玻
            accents = aurora,
            glassTop = cs.surface.copy(alpha = if (dark) 0.90f else 0.95f),
            glassBottom = cs.surface.copy(alpha = if (dark) 0.58f else 0.60f),
            tint = Brush.horizontalGradient(
                listOf(
                    aurora[0].copy(alpha = 0.14f),
                    aurora[1].copy(alpha = 0.10f),
                    aurora[2].copy(alpha = 0.14f)
                )
            ),
            border = if (dark) Color.White.copy(alpha = 0.22f)
            else Color.White.copy(alpha = 0.80f),
            idleTint = cs.onSurfaceVariant.copy(alpha = 0.64f)
        )
    }
}

@Composable
fun CompactTabBar(
    currentRoute: String,
    nav: NavController,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.surface.luminance() < 0.5f
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomPad = maxOf(8.dp, navBarBottom)
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val haptics = LocalHapticFeedback.current
    val routes = TopLevelRoute.values()
    val selectedIndex = routes.indexOfFirst { currentRoute == it.route }.coerceAtLeast(0)
    val skin = navSkin(NavStyleState.style, cs, dark)
    val capsuleShape = RoundedCornerShape(24.dp)
    val knobShape = RoundedCornerShape(20.dp)

    // Tab 切换（点击 / 拖动松手共用）。
    // v2.2.4 起：调用方**必须**在松手瞬间直接调它，不要串在动画后面。
    val go: (String) -> Unit = { route ->
        Log.d("NavSpeed", "navigate → $route (from $currentRoute)")
        val startDestination = nav.graph.findStartDestination()
        val currentDestId = nav.currentDestination?.id
        if (route == startDestination.route && currentDestId != startDestination.id) {
            val popped = nav.popBackStack(startDestination.id, inclusive = false)
            if (!popped) {
                nav.navigate(route) {
                    popUpTo(startDestination.id) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
        } else {
            nav.navigate(route) {
                popUpTo(startDestination.id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, bottom = bottomPad)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .shadow(
                    elevation = 12.dp,
                    shape = capsuleShape,
                    clip = false,
                    ambientColor = skin.accents[0].copy(alpha = 0.16f),
                    spotColor = skin.accents[0].copy(alpha = 0.16f)
                )
                .clip(capsuleShape)
                .drawBehind {
                    // 1) 玻璃底色（上亮下暗 = 一片玻璃的厚度）
                    drawRect(Brush.verticalGradient(listOf(skin.glassTop, skin.glassBottom)))
                    // 2) 彩色浸染：左紫 / 中青 / 右橙
                    skin.tint?.let { drawRect(it) }
                    // 3) 斜向高光，从左上扫到右下
                    drawRect(
                        Brush.linearGradient(
                            listOf(
                                Color.White.copy(alpha = if (dark) 0.10f else 0.38f),
                                Color.Transparent
                            ),
                            start = Offset.Zero,
                            end = Offset(size.width * 0.75f, size.height)
                        )
                    )
                    // 4) 顶部镜面线
                    drawLine(
                        color = Color.White.copy(alpha = if (dark) 0.22f else 0.85f),
                        start = Offset(12.dp.toPx(), 0.5.dp.toPx()),
                        end = Offset(size.width - 12.dp.toPx(), 0.5.dp.toPx()),
                        strokeWidth = 1.dp.toPx()
                    )
                    // 5) 1dp 玻璃描边
                    drawRoundRect(
                        color = skin.border,
                        cornerRadius = CornerRadius(24.dp.toPx()),
                        style = Stroke(width = 1.dp.toPx())
                    )
                }
        ) {
            val tabW = maxWidth / routes.size
            val tabWPx = with(LocalDensity.current) { tabW.toPx() }
            val maxKnob = tabWPx * (routes.size - 1)
            val scope = rememberCoroutineScope()

            // 变阻器滑块：拖动时用纯状态 dragX（1:1 跟手、不进动画），松手后交给 Animatable 吸附
            val knob = remember { Animatable(selectedIndex * tabWPx) }
            var dragging by remember { mutableStateOf(false) }
            var dragX by remember { mutableFloatStateOf(selectedIndex * tabWPx) }
            var knobIndex by remember { mutableIntStateOf(selectedIndex) }
            val knobScale by animateFloatAsState(
                targetValue = if (dragging) 1.03f else 1f,
                animationSpec = spring(dampingRatio = 0.7f, stiffness = 900f),
                label = "knobScale"
            )

            LaunchedEffect(selectedIndex, tabWPx) {
                if (!dragging) {
                    knobIndex = selectedIndex
                    knob.animateTo(
                        selectedIndex * tabWPx,
                        spring(dampingRatio = 0.76f, stiffness = 420f)
                    )
                }
            }

            // 滑块本体（画在图标之下）
            val knobAccent = skin.accents[knobIndex % skin.accents.size]
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset((if (dragging) dragX else knob.value).roundToInt(), 0)
                    }
                    .graphicsLayer {
                        scaleX = knobScale
                        scaleY = knobScale
                    }
                    .width(tabW)
                    .fillMaxHeight()
                    .padding(horizontal = 3.dp, vertical = 4.dp)
                    .shadow(
                        elevation = if (dragging) 10.dp else 6.dp,
                        shape = knobShape,
                        clip = false,
                        ambientColor = knobAccent.copy(alpha = 0.45f),
                        spotColor = knobAccent.copy(alpha = 0.55f)
                    )
                    .clip(knobShape)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                knobAccent.copy(alpha = if (dark) 0.38f else 0.30f),
                                knobAccent.copy(alpha = 0.10f)
                            )
                        )
                    )
                    .drawBehind {
                        // 内部斜向反光
                        drawRect(
                            Brush.linearGradient(
                                listOf(
                                    Color.White.copy(alpha = if (dark) 0.18f else 0.48f),
                                    Color.Transparent
                                ),
                                start = Offset.Zero,
                                end = Offset(size.width * 0.9f, size.height)
                            )
                        )
                        // 上镜面线 + 下同色反光
                        drawLine(
                            Color.White.copy(alpha = 0.60f),
                            Offset(8.dp.toPx(), 1.dp.toPx()),
                            Offset(size.width - 8.dp.toPx(), 1.dp.toPx()),
                            1.dp.toPx()
                        )
                        drawLine(
                            knobAccent.copy(alpha = 0.35f),
                            Offset(10.dp.toPx(), size.height - 1.dp.toPx()),
                            Offset(size.width - 10.dp.toPx(), size.height - 1.dp.toPx()),
                            1.dp.toPx()
                        )
                        drawRoundRect(
                            color = knobAccent.copy(alpha = 0.46f),
                            cornerRadius = CornerRadius(20.dp.toPx()),
                            style = Stroke(width = 1.dp.toPx())
                        )
                    }
            )

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(routes.size, tabWPx) {
                        detectHorizontalDragGestures(
                            onDragStart = {
                                dragging = true
                                dragX = knob.value
                                knobIndex = (dragX / tabWPx).roundToInt()
                                    .coerceIn(0, routes.size - 1)
                                scope.launch { knob.stop() }
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                val next = (dragX + dragAmount).coerceIn(0f, maxKnob)
                                dragX = next
                                val idx = (next / tabWPx).roundToInt()
                                    .coerceIn(0, routes.size - 1)
                                if (idx != knobIndex) {
                                    knobIndex = idx
                                    // 每跨一档震一下：变阻器的「档位感」
                                    haptics.performHapticFeedback(
                                        HapticFeedbackType.TextHandleMove
                                    )
                                }
                            },
                            onDragEnd = {
                                val target = knobIndex
                                // ★ v2.2.4：**先切页，再让滑块做吸附动画**。
                                // 原来顺序反了：`go()` 排在 `knob.animateTo(...)` 之后，
                                // suspend 会等弹簧收敛才返回（stiffness 460 / damping 0.7 ≈ 0.5~1s），
                                // 于是「手指已经滑到位、页面慢半拍才换」——就是用户说的变阻器切页慢。
                                // 导航与动画本来就该解耦：用户松手那一刻意图已确定，没理由等动画。
                                Log.d("NavSpeed", "dragEnd → go(${routes[target].route})")
                                go(routes[target].route)
                                scope.launch {
                                    // 先让 Animatable 接住拖动终点，再关掉 dragging：
                                    // 顺序反了会有一帧读回旧值，滑块会闪一下。
                                    knob.snapTo(dragX)
                                    dragging = false
                                    knob.animateTo(
                                        target * tabWPx,
                                        spring(dampingRatio = 0.70f, stiffness = 460f)
                                    )
                                }
                            },
                            onDragCancel = {
                                scope.launch {
                                    knob.snapTo(dragX)
                                    dragging = false
                                    knobIndex = selectedIndex
                                    knob.animateTo(
                                        selectedIndex * tabWPx,
                                        spring(dampingRatio = 0.76f, stiffness = 460f)
                                    )
                                }
                            }
                        )
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                for (r in routes) {
                    val selected = currentRoute == r.route
                    val accent = skin.accents[r.ordinal % skin.accents.size]
                    val tint = if (selected) accent else skin.idleTint

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .combinedClickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { go(r.route) },
                                onLongClick = {
                                    val label = NavStyleState.cycle(ctx)
                                    Toast.makeText(
                                        ctx,
                                        "导航风格：$label",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        // 横排：图标 + 文字（与知识库一致）
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            // 选中图标背后一圈同色光晕
                            Box(contentAlignment = Alignment.Center) {
                                if (selected) {
                                    Box(
                                        modifier = Modifier
                                            .size(26.dp)
                                            .background(
                                                Brush.radialGradient(
                                                    listOf(
                                                        accent.copy(alpha = 0.30f),
                                                        Color.Transparent
                                                    )
                                                ),
                                                CircleShape
                                            )
                                    )
                                }
                                Icon(
                                    imageVector = if (selected) r.icon else r.iconIdle,
                                    contentDescription = r.label,
                                    tint = tint,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            Text(
                                text = r.label,
                                color = tint,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.SemiBold
                                else FontWeight.Normal,
                            )
                        }
                    }
                }
            }
        }
    }
}

