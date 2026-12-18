package com.example.jmreader.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.example.jmreader.ui.theme.JmMotion
import com.example.jmreader.ui.theme.JmSpace
import com.example.jmreader.ui.theme.jmTween
import kotlinx.coroutines.launch

/**
 * 统一空态 / 错误态组件（20261018 视觉规范 §3.2 + 动效规范 §2.8）。
 * 结构：Column 居中，top padding 72dp，图标 40dp（iconXl）→ 文案 8dp → 主次文案 4dp。
 * 进场 = 淡入 + 8dp 上浮，250ms（STATE）减速曲线；组件离开组合后再出现会重播，
 * 这正是想要的（错误→空态切换时状态边界可见）。
 */
@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    hint: String? = null,
    actionLabel: String? = null,
    action: (() -> Unit)? = null,
) {
    val alpha = remember { Animatable(0f) }
    val ty = remember { Animatable(8f) }
    // jmTween 是 @Composable，只能在组合期取 spec
    val spec = jmTween(JmMotion.STATE, JmMotion.EaseDecel)
    LaunchedEffect(Unit) {
        launch { alpha.animateTo(1f, spec) }
        launch { ty.animateTo(0f, spec) }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { this.alpha = alpha.value; translationY = ty.value }
            .padding(top = 72.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            icon, contentDescription = null,
            modifier = Modifier.size(40.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Text(title, style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface)
        if (hint != null) {
            Spacer(Modifier.height(JmSpace.xs))
            Text(hint, style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (actionLabel != null && action != null) {
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = action) { Text(actionLabel) }
        }
    }
}

@Composable
fun ErrorState(message: String, onRetry: () -> Unit) {
    // 进场与 EmptyState 同款（淡入 + 8dp 上浮，250ms 减速）
    val alpha = remember { Animatable(0f) }
    val ty = remember { Animatable(8f) }
    val spec = jmTween(JmMotion.STATE, JmMotion.EaseDecel)
    LaunchedEffect(Unit) {
        launch { alpha.animateTo(1f, spec) }
        launch { ty.animateTo(0f, spec) }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { this.alpha = alpha.value; translationY = ty.value }
            .padding(top = 72.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(message, style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error)
        Spacer(Modifier.height(4.dp))
        TextButton(onClick = onRetry) { Text("重试") }
    }
}
