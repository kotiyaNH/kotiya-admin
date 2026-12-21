// From Uiverse.io by codebykay101 - https://uiverse.io/codebykay101/ugly-lion-23
// MIT License, Copyright (c) codebykay101 (CodeByKay)

package ci.kz.kotiya.admin.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.kyant.backdrop.Backdrop

data class FannedGlassCardItem(
    val label: String,
    val badge: String,
    val icon: ImageVector,
    val restingAngle: Float,
    val onClick: () -> Unit,
)

/**
 * Jetpack Compose adaptation of the Uiverse.io fanned glass card deck.
 * Resting state fans 3 translucent glass cards at (-15°, 5°, 25°) with overlap;
 * tapping smoothly animates them (500ms) to 0° and spreads them apart for direct selection.
 */
@Composable
fun FannedGlassCardDeck(
    items: List<FannedGlassCardItem>,
    backdrop: Backdrop,
    darkTheme: Boolean,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val deckInteraction = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(176.dp)
                .pressBounce(deckInteraction, pressedScale = 0.99f)
                .clickable(
                    interactionSource = deckInteraction,
                    indication = null,
                ) { expanded = !expanded },
            contentAlignment = Alignment.Center,
        ) {
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items.forEachIndexed { index, item ->
                    val rotation by animateFloatAsState(
                        targetValue = if (expanded) 0f else item.restingAngle,
                        animationSpec = tween(durationMillis = 500, easing = FastOutSlowInEasing),
                        label = "deck_rot_$index",
                    )
                    val spreadOffset by animateDpAsState(
                        targetValue = when {
                            expanded -> when (index) {
                                0 -> (-8).dp
                                2 -> 8.dp
                                else -> 0.dp
                            }
                            else -> when (index) {
                                0 -> 26.dp
                                2 -> (-26).dp
                                else -> 0.dp
                            }
                        },
                        animationSpec = tween(durationMillis = 500, easing = FastOutSlowInEasing),
                        label = "deck_offset_$index",
                    )

                    val cardInteraction = remember { MutableInteractionSource() }
                    val cardPressed by cardInteraction.collectIsPressedAsState()
                    val cardScale by animateFloatAsState(
                        targetValue = if (cardPressed) 0.93f else 1f,
                        animationSpec = spring(dampingRatio = 0.55f, stiffness = 500f),
                        label = "deck_card_scale_$index",
                    )
                    val cardShape = RoundedCornerShape(14.dp)
                    val textColor = if (darkTheme) Color.White else Color(0xFF0E1726)
                    val topTint = if (darkTheme) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.36f)
                    val stripTint = if (darkTheme) Color.White.copy(alpha = 0.07f) else Color(0xFF0E1726).copy(alpha = 0.06f)

                    Box(
                        modifier = Modifier
                            .zIndex(if (expanded) 1f else index.toFloat())
                            .offset(x = spreadOffset)
                            .graphicsLayer { rotationZ = rotation; scaleX = cardScale; scaleY = cardScale }
                            .width(106.dp)
                            .height(132.dp)
                            .shadow(
                                elevation = 18.dp,
                                shape = cardShape,
                                ambientColor = Color.Black.copy(alpha = 0.28f),
                                spotColor = Color.Black.copy(alpha = 0.32f),
                            )
                            .liquidGlass(
                                backdrop = backdrop,
                                darkTheme = darkTheme,
                                shape = cardShape,
                                blurRadius = 10.dp,
                                lensDepth = 12.dp,
                                surfaceAlpha = if (darkTheme) 0.18f else 0.24f,
                            )
                            .clip(cardShape)
                            .background(Brush.verticalGradient(listOf(topTint, Color.Transparent)))
                            .clickable(
                                interactionSource = cardInteraction,
                                indication = LocalIndication.current,
                            ) {
                                if (!expanded) {
                                    expanded = true
                                } else {
                                    item.onClick()
                                }
                            },
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(bottom = 34.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = item.label,
                                tint = textColor,
                                modifier = Modifier.size(34.dp),
                            )
                            if (item.badge.isNotEmpty()) {
                                Text(
                                    text = item.badge,
                                    color = textColor.copy(alpha = 0.72f),
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(top = 6.dp),
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(34.dp)
                                .background(stripTint),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = item.label,
                                color = textColor,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        }

        Text(
            text = if (expanded) "点击卡片直达对应模块 · 再次点击空白处收起" else "点击玻璃卡组展开快捷入口",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
