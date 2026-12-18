package com.example.jmreader.ui.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.jmreader.R
import kotlin.math.PI
import kotlin.math.sin

private const val DUR_MS = 2400

// 所有 dp 尺寸均位于 4dp 网格。
private const val SEED_MIN_DP = 8
private const val SEED_MAX_DP = 32
private const val HALO_MIN_DP = 16
private const val HALO_MAX_DP = 320
private const val RING_STROKE_DP = 4

private const val PAGE_WIDTH_DP = 160
private const val PAGE_HEIGHT_DP = 208
private const val PAGE_RADIUS_DP = 16
private const val PAGE_PADDING_HORIZONTAL_DP = 24
private const val PAGE_PADDING_VERTICAL_DP = 16
private const val PAGE_BORDER_DP = 4

private const val ICON_DP = 96
private const val TITLE_GAP_DP = 8
private const val TITLE_SIZE_SP = 32
private const val TITLE_LINE_HEIGHT_SP = 36

private const val RING_ONE_MAX_DP = 240
private const val RING_TWO_MAX_DP = 288
private const val RING_THREE_MAX_DP = 336

private val StandardOut = CubicBezierEasing(0.2f, 0f, 0f, 1f)
private val InkOut = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

private fun segment(timeMs: Float, startMs: Float, endMs: Float): Float {
    if (endMs <= startMs) return 0f
    return ((timeMs - startMs) / (endMs - startMs)).coerceIn(0f, 1f)
}

private fun mix(start: Float, end: Float, fraction: Float): Float =
    start + (end - start) * fraction

/**
 * 开屏动画：墨滴晕染·漫画开卷。
 *
 * 时间线：
 * 0.0–0.2s   墨滴核心显现并放大
 * 0.1–1.1s   径向墨色光晕扩散
 * 0.3–1.9s   三道漫画分镜圆环依次展开
 * 0.7–1.6s   品牌页由小到大、从下向上显现
 * 1.0–1.9s   图标显现
 * 1.2–2.1s   JM 文字显现
 * 1.7–2.3s   轻微回稳
 *
 * 全部动效由单个 Animatable 驱动，不使用视频、序列帧或新增依赖。
 */
@Composable
fun JmSplash(onFinished: () -> Unit) {
    val timeline = remember { Animatable(0f) }
    var finished by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        timeline.animateTo(
            targetValue = DUR_MS.toFloat(),
            animationSpec = tween(
                durationMillis = DUR_MS,
                easing = LinearEasing
            )
        )

        if (!finished) {
            finished = true
            onFinished()
        }
    }

    val timeMs = timeline.value
    val colorScheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }

    // 墨滴核心：0–200ms。
    val seedProgress = StandardOut.transform(segment(timeMs, 0f, 200f))
    val seedAlpha =
        segment(timeMs, 0f, 120f) *
            (1f - segment(timeMs, 900f, 1400f))

    // 径向光晕：100–1100ms，随后在 1600–2300ms 收束。
    val haloProgress = InkOut.transform(segment(timeMs, 100f, 1100f))
    val haloAlpha =
        segment(timeMs, 100f, 300f) *
            (1f - segment(timeMs, 1600f, 2300f))

    // 三道分镜圆环。
    val ringOneProgress =
        StandardOut.transform(segment(timeMs, 300f, 1300f))
    val ringOneAlpha =
        segment(timeMs, 300f, 500f) *
            (1f - segment(timeMs, 1000f, 1700f))

    val ringTwoProgress =
        StandardOut.transform(segment(timeMs, 500f, 1600f))
    val ringTwoAlpha =
        segment(timeMs, 500f, 700f) *
            (1f - segment(timeMs, 1300f, 2000f))

    val ringThreeProgress =
        StandardOut.transform(segment(timeMs, 700f, 1900f))
    val ringThreeAlpha =
        segment(timeMs, 700f, 900f) *
            (1f - segment(timeMs, 1600f, 2300f))

    // 品牌页：700–1600ms。
    val pageReveal = InkOut.transform(segment(timeMs, 700f, 1600f))
    val pageAlpha = segment(timeMs, 700f, 1100f)

    // 图标：1000–1900ms。
    val iconReveal = StandardOut.transform(segment(timeMs, 1000f, 1900f))
    val iconAlpha = segment(timeMs, 1000f, 1300f)

    // 文字：1200–2100ms。
    val titleReveal = StandardOut.transform(segment(timeMs, 1200f, 2100f))
    val titleAlpha = segment(timeMs, 1200f, 1500f)

    // 1700–2300ms 的单次轻微放大回稳，不产生旋转。
    val settle = sin(
        PI.toFloat() * segment(timeMs, 1700f, 2300f)
    )

    val pageScale =
        (0.72f + 0.28f * pageReveal) *
            (1f + 0.02f * settle)

    val iconScale =
        (0.84f + 0.16f * iconReveal) *
            (1f + 0.015f * settle)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colorScheme.background)
            // 点击整屏跳过；实际淡出由 MainActivity 的 AnimatedVisibility 完成。
            .clickable(
                interactionSource = interactionSource,
                indication = null
            ) {
                if (!finished) {
                    finished = true
                    onFinished()
                }
            }
    ) {
        // 墨滴、径向光晕与漫画分镜圆环。
        Canvas(
            modifier = Modifier.fillMaxSize()
        ) {
            val center = Offset(
                x = size.width / 2f,
                y = size.height / 2f
            )

            val haloRadius = mix(
                HALO_MIN_DP.toFloat(),
                HALO_MAX_DP.toFloat(),
                haloProgress
            ).dp.toPx()

            if (haloRadius > 0f && haloAlpha > 0f) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            lerp(
                                colorScheme.background,
                                colorScheme.primaryContainer,
                                0.92f
                            ),
                            lerp(
                                colorScheme.background,
                                colorScheme.primaryContainer,
                                0.46f
                            ),
                            lerp(
                                colorScheme.background,
                                colorScheme.primaryContainer,
                                0.12f
                            ),
                            lerp(
                                colorScheme.background,
                                colorScheme.primaryContainer,
                                0f
                            )
                        ),
                        center = center,
                        radius = haloRadius
                    ),
                    radius = haloRadius,
                    center = center,
                    alpha = haloAlpha
                )
            }

            if (ringOneAlpha > 0f) {
                drawCircle(
                    color = lerp(
                        colorScheme.primary,
                        colorScheme.background,
                        0.18f
                    ),
                    radius = mix(
                        16f,
                        RING_ONE_MAX_DP.toFloat(),
                        ringOneProgress
                    ).dp.toPx(),
                    center = center,
                    alpha = ringOneAlpha,
                    style = Stroke(
                        width = RING_STROKE_DP.dp.toPx()
                    )
                )
            }

            if (ringTwoAlpha > 0f) {
                drawCircle(
                    color = lerp(
                        colorScheme.primary,
                        colorScheme.background,
                        0.42f
                    ),
                    radius = mix(
                        12f,
                        RING_TWO_MAX_DP.toFloat(),
                        ringTwoProgress
                    ).dp.toPx(),
                    center = center,
                    alpha = ringTwoAlpha,
                    style = Stroke(
                        width = RING_STROKE_DP.dp.toPx()
                    )
                )
            }

            if (ringThreeAlpha > 0f) {
                drawCircle(
                    color = lerp(
                        colorScheme.primary,
                        colorScheme.background,
                        0.64f
                    ),
                    radius = mix(
                        8f,
                        RING_THREE_MAX_DP.toFloat(),
                        ringThreeProgress
                    ).dp.toPx(),
                    center = center,
                    alpha = ringThreeAlpha,
                    style = Stroke(
                        width = RING_STROKE_DP.dp.toPx()
                    )
                )
            }

            if (seedAlpha > 0f) {
                drawCircle(
                    color = colorScheme.primary,
                    radius = mix(
                        SEED_MIN_DP.toFloat(),
                        SEED_MAX_DP.toFloat(),
                        seedProgress
                    ).dp.toPx(),
                    center = center,
                    alpha = seedAlpha
                )
            }
        }

        // 居中的漫画品牌页。
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(
                        width = PAGE_WIDTH_DP.dp,
                        height = PAGE_HEIGHT_DP.dp
                    )
                    .graphicsLayer {
                        scaleX = pageScale
                        scaleY = pageScale
                        this.alpha = pageAlpha
                        translationY =
                            12.dp.toPx() * (1f - pageReveal)
                    }
                    .clip(
                        RoundedCornerShape(PAGE_RADIUS_DP.dp)
                    )
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                lerp(
                                    colorScheme.surface,
                                    colorScheme.primaryContainer,
                                    0.78f
                                ),
                                lerp(
                                    colorScheme.surface,
                                    colorScheme.primaryContainer,
                                    0.46f
                                )
                            )
                        )
                    )
                    .border(
                        width = PAGE_BORDER_DP.dp,
                        color = lerp(
                            colorScheme.primary,
                            colorScheme.outline,
                            0.35f
                        ),
                        shape = RoundedCornerShape(PAGE_RADIUS_DP.dp)
                    )
                    .padding(
                        horizontal = PAGE_PADDING_HORIZONTAL_DP.dp,
                        vertical = PAGE_PADDING_VERTICAL_DP.dp
                    ),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Image(
                        painter = painterResource(R.drawable.jm_splash_icon),
                        contentDescription = null,
                        modifier = Modifier
                            .size(ICON_DP.dp)
                            .graphicsLayer {
                                scaleX = iconScale
                                scaleY = iconScale
                                this.alpha = iconAlpha
                            },
                        contentScale = ContentScale.Fit,
                        colorFilter = ColorFilter.tint(
                            colorScheme.onPrimaryContainer
                        )
                    )

                    Spacer(
                        modifier = Modifier.height(TITLE_GAP_DP.dp)
                    )

                    Text(
                        text = "JM",
                        modifier = Modifier.graphicsLayer {
                            this.alpha = titleAlpha
                            translationY =
                                8.dp.toPx() * (1f - titleReveal)
                        },
                        color = colorScheme.onPrimaryContainer,
                        fontSize = TITLE_SIZE_SP.sp,
                        lineHeight = TITLE_LINE_HEIGHT_SP.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
