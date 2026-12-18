package com.example.jmreader.ui.search

import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.jmreader.data.local.Book
import com.example.jmreader.ui.LocalBarCollapseProgress
import com.example.jmreader.ui.LocalBottomBarInset
import com.example.jmreader.ui.Routes
import com.example.jmreader.ui.UiState
import com.example.jmreader.ui.components.BackToTopButton
import com.example.jmreader.ui.components.ComicGrid
import com.example.jmreader.ui.components.EmptyState
import com.example.jmreader.ui.components.ErrorState
import com.example.jmreader.ui.components.JmChip
import com.example.jmreader.ui.theme.JmMotion
import com.example.jmreader.ui.theme.JmSpace
import com.example.jmreader.ui.theme.jmTween
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * 搜索页头部零件（v2.2.3 从 SearchScreen.kt 941 行的巨石里拆出，**纯搬移、零行为变化**）。
 * 拆的理由：每次改头部高度/收起动画/留白都要在 900 行里翻，容易误伤网格。
 */

@Composable
internal fun IosSearchField(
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
            .height(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(
                1.dp,
                if (focused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                RoundedCornerShape(14.dp)
            )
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

internal fun CategoryFilterRow(
    categories: List<String>,
    keyword: String,
    onPick: (String) -> Unit,
    sortLabel: String,
    sortOpen: Boolean,
    onToggleSort: () -> Unit,
    modifier: Modifier = Modifier,
    /** v2.0.9：进「分类浏览」页（分类 chip 目前只是关键词快捷入口，真正的分类筛选在这里）。 */
    onOpenCategories: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // ⚠️ 显式 height：Row 内的 LazyRow 不给高度会被量满并吃掉兄弟节点点击
        LazyRow(
            modifier = Modifier
                .weight(1f)
                .height(40.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 「全部」= 不过滤。「推荐」默认列表待接口支持（用户说"这个以后再说"）
            // 视觉规范 S10：IosChip 迁出为 JmChip（ui/components/JmChip.kt）
            // v2.0.9：最左侧加「分类」入口 —— 之前的分类 chip 只是把标签当关键词搜，
            // 真正的分类浏览（categories/filter）一直没有入口。
            if (onOpenCategories != null) {
                item { JmChip("分类", selected = false) { onOpenCategories.invoke() } }
            }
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

internal fun SortButton(label: String, open: Boolean, onClick: () -> Unit) {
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
            // v2.0.9：左侧 padding 全部去掉，排序按钮**直接贴右边缘**（右缘仍由父容器 20dp 页边距约束），
            // 让出的宽度全给 chip 行 —— 分类行最左边新增了「分类」入口，原来 8dp 的空当纯属白占。
            .height(40.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(start = 8.dp, end = 0.dp),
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

internal fun SortPanel(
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

internal data class SortOpt(val order: String, val time: String, val label: String)

