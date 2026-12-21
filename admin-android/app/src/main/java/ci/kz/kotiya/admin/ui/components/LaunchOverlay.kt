package ci.kz.kotiya.admin.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin

private val LaunchBg = Color(0xFF3B0D0D)
private val LaunchPink = Color(0xFFFF8A8A)
private val LaunchWhite = Color(0xFFEBEBEB)
private val LaunchParticle = Color(0xFFC23B3B)

/**
 * 开屏动画（同 iOS 管理后台编排）：
 * 深红背景铺满，K 白字 + 粉齿轮占 O 位全程转动，下排 TIYA. 粉字；
 * 放大定格 -> 齿轮缩小飞右上角、K 上移离开、TIYA. 每字隔 0.09s 依次旋转掉落、
 * 红颗粒渐入散开 -> 整层模糊消失进后台。总时长约 2 秒。
 */
@Composable
fun LaunchOverlay(onDone: () -> Unit) {
    var phase by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        phase = 1
        delay(850)
        phase = 2
        delay(600)
        phase = 3
        delay(500)
        onDone()
    }

    val enterScale by animateFloatAsState(
        targetValue = if (phase == 0) 0.55f else 1f,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = 220f),
        label = "launch_scale",
    )
    val enterAlpha by animateFloatAsState(
        targetValue = if (phase == 0) 0f else 1f,
        animationSpec = tween(durationMillis = 300),
        label = "launch_alpha",
    )
    val exitAlpha by animateFloatAsState(
        targetValue = if (phase >= 3) 0f else 1f,
        animationSpec = tween(durationMillis = 450),
        label = "launch_exit_alpha",
    )
    val exitBlur by animateDpAsState(
        targetValue = if (phase >= 3) 24.dp else 0.dp,
        animationSpec = tween(durationMillis = 450),
        label = "launch_exit_blur",
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .blur(exitBlur)
            .graphicsLayer { alpha = exitAlpha }
            .background(LaunchBg)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { /* 开屏期间吞掉点击 */ },
        contentAlignment = Alignment.Center,
    ) {
        val boxMaxHeight = maxHeight
        if (phase >= 2) {
            LaunchParticles(modifier = Modifier.fillMaxSize())
        }

        val gearSize by animateDpAsState(
            targetValue = if (phase >= 2) 26.dp else 62.dp,
            animationSpec = spring(dampingRatio = 0.85f, stiffness = 160f),
            label = "launch_gear_size",
        )
        // 齿轮落点对齐右上角（距右/上边缘留白），而非按比例漂移
        val gearOffsetX by animateDpAsState(
            targetValue = if (phase >= 2) maxWidth / 2 - 44.dp else 0.dp,
            animationSpec = spring(dampingRatio = 0.85f, stiffness = 160f),
            label = "launch_gear_x",
        )
        val gearOffsetY by animateDpAsState(
            targetValue = if (phase >= 2) -(maxHeight / 2) + 56.dp else 0.dp,
            animationSpec = spring(dampingRatio = 0.85f, stiffness = 160f),
            label = "launch_gear_y",
        )
        val kOffsetY by animateDpAsState(
            targetValue = if (phase >= 2) -(maxHeight * 0.62f) else 0.dp,
            animationSpec = spring(dampingRatio = 0.85f, stiffness = 160f),
            label = "launch_k_y",
        )

        Column(
            modifier = Modifier.graphicsLayer {
                scaleX = enterScale
                scaleY = enterScale
                alpha = enterAlpha
            },
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "K",
                    fontSize = 76.sp,
                    fontWeight = FontWeight.Black,
                    color = LaunchWhite,
                    modifier = Modifier.offset(y = kOffsetY),
                )
                SpinningGear(
                    modifier = Modifier
                        .offset(x = gearOffsetX, y = gearOffsetY)
                        .size(gearSize),
                )
            }
            Row {
                "TIYA.".forEachIndexed { index, ch ->
                    FallingLetter(
                        letter = ch,
                        index = index,
                        falling = phase >= 2,
                        dropDistance = boxMaxHeight * 0.62f,
                    )
                }
            }
        }
    }
}

@Composable
private fun SpinningGear(modifier: Modifier = Modifier) {
    val angle by rememberInfiniteTransition(label = "launch_gear_spin").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 2400, easing = LinearEasing)),
        label = "launch_gear_angle",
    )
    Icon(
        imageVector = Icons.Filled.Settings,
        contentDescription = null,
        tint = LaunchPink,
        modifier = modifier.graphicsLayer { rotationZ = angle },
    )
}

@Composable
private fun FallingLetter(
    letter: Char,
    index: Int,
    falling: Boolean,
    dropDistance: androidx.compose.ui.unit.Dp,
) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(falling) {
        if (falling) {
            delay(index * 90L)
            progress.animateTo(1f, spring(dampingRatio = 0.85f, stiffness = 160f))
        }
    }
    val p = progress.value
    Text(
        text = letter.toString(),
        fontSize = 60.sp,
        fontWeight = FontWeight.Black,
        color = LaunchPink,
        modifier = Modifier
            .offset(y = dropDistance * p)
            .graphicsLayer {
                rotationZ = p * if (index % 2 == 0) 10f else -9f
                alpha = 1f - p * 0.25f
            },
    )
}

/** 红色颗粒：从中心渐入、向外散开再变淡（alpha 走正弦包络，不突然出现）。 */
@Composable
private fun LaunchParticles(modifier: Modifier = Modifier) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(durationMillis = 900))
    }
    val seeds = remember {
        List(90) { i ->
            Triple(
                ((i * 37) % 100) / 100f,
                ((i * 53) % 100) / 100f,
                (2 + (i * 7) % 6).toFloat(),
            )
        }
    }
    Canvas(modifier = modifier) {
        val p = progress.value
        val envelope = sin(p * PI).toFloat().coerceIn(0f, 1f)
        seeds.forEach { (fx, fy, radius) ->
            val x = size.width * (0.5f + (fx - 0.5f) * p)
            val y = size.height * (0.5f + (fy - 0.5f) * p)
            drawCircle(
                color = LaunchParticle.copy(alpha = 0.9f * envelope),
                radius = radius,
                center = Offset(x, y),
            )
        }
    }
}
