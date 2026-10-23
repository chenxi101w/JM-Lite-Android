package com.example.jmreader.ui.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.example.jmreader.R
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * 开屏动画：图标当作**一张有厚度的卡片**在原地转 360°。
 *
 * 数值对齐 `jm-splash/jm_splash_v4_spin.mp4`（离线渲的那版）：
 *   · 入场 0.05~0.45s，scale 0.70→1.0，easeOutBack(1.55)
 *   · 自转 0.35~1.75s，0→360°，easeInOutCubic（进慢-中快-收慢）
 *   · 卡片厚度 16px（按 660px 卡宽折算 → 这里用比例），侧面比正面暗
 *   · 平视：**不加俯仰角**，相机与卡片同高；因此 0°/360° 时看不到厚度，这是对的
 *   · 高光随 sin(theta) 横移，正对时最亮、侧对时最暗
 *
 * 为什么不用 mp4：包体 +3.4MB，且冷启动容易错过首帧；这里零资源、随第一帧就能画。
 */
private const val DUR_MS = 2400
private const val CARD_DP = 168f
private val BackOut = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)
private val InOutCubic = CubicBezierEasing(0.65f, 0f, 0.35f, 1f)

private fun seg(p: Float, a: Float, b: Float): Float =
    if (b <= a) 0f else ((p - a) / (b - a)).coerceIn(0f, 1f)

@Composable
fun JmSplash(onFinished: () -> Unit) {
    val progress = remember { Animatable(0f) }
    var finished by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(DUR_MS, easing = androidx.compose.animation.core.LinearEasing))
        if (!finished) {
            finished = true
            onFinished()
        }
    }

    val p = progress.value
    val t = p                                  // 0..1 归一化时间
    val density = LocalDensity.current.density

    // 入场缩放
    val scaleIn = seg(t, 0.02f, 0.19f)
    val scale = 0.70f + 0.30f * BackOut.transform(scaleIn)
    val alphaIn = seg(t, 0.02f, 0.13f)

    // 自转角度
    val spin = InOutCubic.transform(seg(t, 0.145f, 0.73f))
    val deg = spin * 360f
    val rad = Math.toRadians(deg.toDouble())
    val ct = cos(rad).toFloat()
    val st = sin(rad).toFloat()
    val front = ct >= 0f

    val bg = MaterialTheme.colorScheme.background
    val cardW = CARD_DP.dp
    val radius = 22.dp                       // 与卡片圆角（图标 20%）一致

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        lerp(bg, MaterialTheme.colorScheme.primaryContainer, 0.42f),
                        bg
                    ),
                    radius = 900f
                )
            )
            // v2.0.8：点一下整屏直接跳过开屏
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                if (!finished) {
                    finished = true
                    onFinished()
                }
            },
        contentAlignment = Alignment.Center
    ) {
        // 接触投影：卡片转动时宽度收窄、浓度不变
        Canvas(
            modifier = Modifier
                .size(width = (CARD_DP * 0.95f).dp, height = 44.dp)
                .graphicsLayer { translationY = CARD_DP.dp.toPx() * 0.60f }
        ) {
            val w = size.width * (0.42f + 0.58f * abs(ct))
            val h = size.height * 0.55f
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(Color.Black.copy(alpha = 0.30f), Color.Transparent),
                    center = Offset(size.width / 2, h),
                    radius = w * 0.62f
                ),
                topLeft = Offset((size.width - w) / 2, h * 0.4f),
                size = Size(w, h)
            )
        }

        Box(contentAlignment = Alignment.Center) {
            // ── 卡片厚度：3 层错位挤出（沿 -x 方向，随 sin 变化；侧壁比正面暗） ──
            for (i in 1..3) {
                val k = i / 3f
                ThicknessPlate(
                    front = front,
                    deg = deg,
                    camera = 16f * density,
                    scale = scale,
                    alpha = alphaIn,
                    offsetX = (-k * 7.5f * st) * density,
                    edgeShade = k,
                    radius = radius,
                    widthDp = CARD_DP
                )
            }

            // ── 卡面 ──
            CardFace(
                front = front,
                deg = deg,
                camera = 16f * density,
                scale = scale,
                alpha = alphaIn,
                radius = radius,
                widthDp = CARD_DP
            )

            // ── 光泽扫过：正对最亮，侧对消失 ──
            val gloss = abs(ct).coerceIn(0f, 1f)
            if (gloss > 0.04f) {
                Box(
                    modifier = Modifier
                        .size(cardW)
                        .graphicsLayer {
                            rotationY = deg
                            cameraDistance = 16f * density
                            scaleX = scale
                            scaleY = scale
                            this.alpha = alphaIn * gloss * 0.55f
                        }
                        .clip(RoundedCornerShape(radius))
                        .background(
                            Brush.linearGradient(
                                0f to Color.White.copy(alpha = 0.0f),
                                0.32f to Color.White.copy(alpha = 0.55f),
                                0.52f to Color.White.copy(alpha = 0.10f),
                                1f to Color.White.copy(alpha = 0f),
                                start = Offset(0f + (CARD_DP * 0.6f * st), 0f),
                                end = Offset(CARD_DP * 0.9f + (CARD_DP * 0.6f * st), CARD_DP)
                            )
                        )
                )
            }
        }
    }
}

/** 侧壁：整块纯色剪影，用 SRC_IN 把图标 alpha 当形状，越靠内越暗。 */
@Composable
private fun ThicknessPlate(
    front: Boolean,
    deg: Float,
    camera: Float,
    scale: Float,
    alpha: Float,
    offsetX: Float,
    edgeShade: Float,
    radius: Dp,
    widthDp: Float
) {
    val base = MaterialTheme.colorScheme.primary
    val wall = lerp(base, Color.Black, 0.18f + 0.42f * edgeShade)
    Box(
        modifier = Modifier
            .size(widthDp.dp)
            .graphicsLayer {
                rotationY = deg
                cameraDistance = camera
                scaleX = scale
                scaleY = scale
                translationX = offsetX
                this.alpha = alpha
            }
    ) {
        if (front) {
            Image(
                painter = painterResource(R.drawable.jm_splash_icon),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
                colorFilter = ColorFilter.tint(wall, BlendMode.SrcIn)
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { scaleX = -1f }      // 背面透视会镜像，先反一次
                    .clip(RoundedCornerShape(radius))
                    .background(wall)
            )
        }
    }
}

/** 卡面：正面 = 图标；背面 = 深色卡背 + 压印字。 */
@Composable
private fun CardFace(
    front: Boolean,
    deg: Float,
    camera: Float,
    scale: Float,
    alpha: Float,
    radius: Dp,
    widthDp: Float
) {
    Box(
        modifier = Modifier
            .size(widthDp.dp)
            .graphicsLayer {
                rotationY = deg
                cameraDistance = camera
                scaleX = scale
                scaleY = scale
                this.alpha = alpha
            }
    ) {
        if (front) {
            Image(
                painter = painterResource(R.drawable.jm_splash_icon),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { scaleX = -1f }
                    .clip(RoundedCornerShape(radius))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.92f),
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.62f)
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "JM",
                    fontSize = 44.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White.copy(alpha = 0.92f)
                )
            }
        }
    }
}
