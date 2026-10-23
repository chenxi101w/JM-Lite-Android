package com.example.jmreader.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.jmreader.ui.theme.JmMotion
import com.example.jmreader.ui.theme.jmTween
import com.example.jmreader.ui.theme.motionDuration

/**
 * 回顶按钮（20261019 布局重构规范 §1.8 新增全局组件）。
 *
 * 结构照参考 BackToTopButton.kt：SmallFAB 尺寸（40dp）、右下 16dp、fade+slide 进出；
 * 触发条件由调用方决定（规范建议 firstVisibleItemIndex > 0）。
 *
 * 冷白适配（规范原文）：不上 onPrimary 白底 —— 白底在冷白页面上没有对比；
 * 容器 = surface + 1dp outlineVariant 描边 + 图标 onSurface（与底栏同语言）。
 *
 * 动效：进场 fade + slide 减速 220ms（JmMotion.CONTENT / EaseDecel），
 *       退场 fade + slide 加速 160ms（JmMotion.COLLAPSE / EaseAccel）—— 均尊重系统「关闭动画」。
 */
@Composable
fun BackToTopButton(
    visible: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ctx = LocalContext.current
    // jmTween 是 Float 版；slide 需要 IntOffset 版 tween（同样走 motionDuration 尊重无障碍）
    val enterSpec = tween<IntOffset>(
        durationMillis = motionDuration(JmMotion.CONTENT, ctx),
        easing = JmMotion.EaseDecel
    )
    val exitSpec = tween<IntOffset>(
        durationMillis = motionDuration(JmMotion.COLLAPSE, ctx),
        easing = JmMotion.EaseAccel
    )
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(jmTween(JmMotion.CONTENT, JmMotion.EaseDecel)) +
            slideInVertically(enterSpec) { it },
        exit = fadeOut(jmTween(JmMotion.COLLAPSE, JmMotion.EaseAccel)) +
            slideOutVertically(exitSpec) { it },
        modifier = modifier
    ) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shadowElevation = 0.dp,
            modifier = Modifier.size(40.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Filled.KeyboardArrowUp,
                    contentDescription = "回到顶部",
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}
