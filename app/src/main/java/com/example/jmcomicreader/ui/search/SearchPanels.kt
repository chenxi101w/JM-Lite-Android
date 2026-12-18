package com.example.jmreader.ui.search

import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.translate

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
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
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
 * 搜索页的「空状态」零件：骨架屏与历史面板（v2.2.3 拆出，纯搬移）。
 */

@Composable
internal fun SearchSkeleton(topPadding: Dp) {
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
                                .padding(top = 8.dp)
                                .fillMaxWidth(0.5f)
                                .height(12.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(cs.surfaceVariant.copy(alpha = alpha))
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun SearchHistoryPanel(
    terms: List<String>,
    onPick: (String) -> Unit,
    // v2.5.6：历史软删除还原区（hiddenTerms 为空 = 不显示该区）
    hiddenTerms: List<String> = emptyList(),
    onHide: ((String) -> Unit)? = null,
    onRestore: ((String) -> Unit)? = null,
    onPurge: (() -> Unit)? = null,
    onClear: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    blurSource: androidx.compose.ui.graphics.layer.GraphicsLayer? = null,
    topOffset: androidx.compose.ui.unit.Dp = 8.dp,
) {
    // v2.2.3：面板自己做「局部毛玻璃」—— 把外层内容层的已模糊图形层按面板位置平移后画进来。
    // blurSource 必须参与绘制，丢了这个面板就退化成普通白卡片。
    val topPadPx = with(androidx.compose.ui.platform.LocalDensity.current) { topOffset.toPx() }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .drawBehind {
                blurSource?.let { layer ->
                    translate(left = 0f, top = -topPadPx) { drawLayer(layer) }
                }
            }
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.88f))
            .border(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant,
                RoundedCornerShape(16.dp),
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "搜索历史",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (onClear != null) {
                Text(
                    "清空",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable { onClear() },
                )
            }
        }
        if (terms.isEmpty()) {
            Text(
                "暂无搜索历史",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 12.dp),
            )
        } else {
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                terms.forEach { term ->
                    // v2.5.6：长按 chip = 软删除该历史词（可在下方「已隐藏」区还原）
                    Box(Modifier.combinedClickable(
                        onClick = { onPick(term) },
                        onLongClick = { onHide?.invoke(term) },
                    )) {
                        JmChip(term, selected = false, onClick = {})
                    }
                }
            }
        }
        // v2.5.6：已隐藏历史还原区（hiddenTerms 非空才显示）
        if (hiddenTerms.isNotEmpty()) {
            Text(
                "已隐藏 ${hiddenTerms.size} 条",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 12.dp),
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                hiddenTerms.forEach { hidden ->
                    Text(
                        hidden,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onRestore?.invoke(hidden) }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
            if (onPurge != null) {
                Text(
                    "彻底清空隐藏记录",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .clickable { onPurge() },
                )
            }
        }
    }
}
