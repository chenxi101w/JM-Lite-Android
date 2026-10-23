package com.example.jmreader.ui.theme

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 冷白极简 · 动效令牌（2026-10-18）。
 * 新场景先查这里，禁止裸写新时长；LinearEasing 全工程只允许下载进度条一处（既有豁免）。
 */
object JmMotion {
    /** 按下/松开微反馈：底栏 Tab、角按钮、清空钮 */
    const val PRESS = 100
    /** 按压缩放：chip / SortButton（沿 v1.29.0 既有手感） */
    const val SCALE = 120
    /** 内容进出：列表条目进场、排序面板展开 */
    const val CONTENT = 220
    /** 收起：排序面板收起、搜索栏下滑收起 */
    const val COLLAPSE = 160
    /** 状态切换：空态/错误态进场、骨架→内容 */
    const val STATE = 250

    /** 标准：M3 FastOutSlowIn（tween 默认）。颜色/透明度/缩放等非位移变化 */
    val EaseStandard: Easing = FastOutSlowInEasing
    /** 减速：进场 / 展开 —— 快出缓停 */
    val EaseDecel: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    /** 加速：退场 / 收起 —— 缓出快走 */
    val EaseAccel: Easing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
}

/** 系统关闭动画（ANIMATOR_DURATION_SCALE = 0）时一切时长归 0 —— 无障碍硬要求，不是可选项。 */
fun motionDuration(default: Int, context: Context): Int = runCatching {
    val scale = Settings.Global.getFloat(
        context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f
    )
    if (scale <= 0f) 0 else default
}.getOrDefault(default)

/** 片段内用它替换裸 tween()：自动尊重系统「关闭动画」设置。 */
@Composable
fun jmTween(duration: Int, easing: Easing = JmMotion.EaseStandard): TweenSpec<Float> =
    tween(
        durationMillis = motionDuration(duration, LocalContext.current),
        easing = easing
    )

/**
 * 列表条目进场：淡入 + 12dp 上浮；前 8 项按 30ms 错峰，第 9 项起不延迟。
 * enabled=false 时原样返回 —— 进场只在首屏第一拨发生（接线见各页面片段）。
 * 只写 graphicsLayer 的 alpha / translationY：不触发布局，滚动零重排。
 *
 * v2.0.8：新增 [shouldAnimate] —— 在协程里**延迟读取**（不参与组合），
 * 用户一旦开始滚动，尚未起播的条目直接落到终态，不再从透明淡入。
 * 这样滚动中滑进视口的封面不会「掉队」，也不会因为状态翻转让整屏卡片重组。
 */
@Composable
fun Modifier.jmEnter(
    index: Int,
    enabled: Boolean,
    shouldAnimate: () -> Boolean = { true },
): Modifier {
    if (!enabled) return this
    val alpha = remember { Animatable(0f) }
    val ty = remember { Animatable(12f) }
    // 注意：jmTween 是 @Composable，只能在组合期取 spec，不能放进 LaunchedEffect 里调
    val spec = jmTween(JmMotion.CONTENT, JmMotion.EaseDecel)
    LaunchedEffect(Unit) {
        // 用户已经在滚动：直接到终态，避免滚动中新卡片透明一瞬
        if (!shouldAnimate()) {
            alpha.snapTo(1f)
            ty.snapTo(0f)
            return@LaunchedEffect
        }
        delay((index.coerceAtMost(7)) * 30L)
        if (!shouldAnimate()) {
            alpha.snapTo(1f)
            ty.snapTo(0f)
            return@LaunchedEffect
        }
        launch { alpha.animateTo(1f, spec) }
        launch { ty.animateTo(0f, spec) }
    }
    return graphicsLayer {
        this.alpha = alpha.value
        translationY = ty.value
    }
}
