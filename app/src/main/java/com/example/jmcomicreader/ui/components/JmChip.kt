package com.example.jmreader.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.example.jmreader.ui.theme.JmMotion
import com.example.jmreader.ui.theme.JmSpace
import com.example.jmreader.ui.theme.jmTween

/**
 * 筛选 chip（v2.0.7 按知识库 `HomeScreen` 的 `FilterChip` 重做）。
 *
 * 参考：M3 FilterChip，圆角 20dp，选中 = primary 底 + onPrimary 字；
 * 未选中 = 透明底 + 1dp outlineVariant 描边 + onSurfaceVariant 字。
 * 高 32dp（JmSpace.chipH）· 水平内边距 12dp。
 * 按下保留 scale 0.96（120ms），无涟漪（indication=null）。
 *
 * 只承接「筛选 chip」（点了发起搜索）语义；设置页 ChipRow、详情页标签是
 * 表单选项语义（M3 FilterChip），保留原生组件不迁。
 */
@Composable
fun JmChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = jmTween(JmMotion.SCALE), label = "chipPress"
    )
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier = Modifier
            .height(JmSpace.chipH)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .background(
                when {
                    selected -> Brush.verticalGradient(
                        listOf(
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.98f),
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.74f)
                        )
                    )
                    pressed -> Brush.verticalGradient(
                        listOf(
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f),
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                        )
                    )
                    // v2.0.8：未选中 = 上亮下透的玻璃渐变，平色页面上也有玻璃质感
                    else -> Brush.verticalGradient(
                        listOf(
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.55f)
                        )
                    )
                }
            )
            .border(
                width = 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.90f)
                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.60f),
                shape = shape
            )
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
