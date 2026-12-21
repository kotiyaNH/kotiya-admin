package ci.kz.kotiya.admin.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ci.kz.kotiya.admin.data.AdminTab
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

/**
 * v2.7.8 UI 设计令牌（预览方向：深灰底、粉红点缀、圆角卡片全页统一）。
 * 全页卡片只用这三个圆角：普通卡 24dp、大卡/登录卡 28dp、卡内小块 16dp，
 * 不再各页自定 20/22/26/30，避免圆角大小不一。
 */
val AdminCardShape = RoundedCornerShape(24.dp)
val AdminLargeCardShape = RoundedCornerShape(28.dp)
val AdminInnerShape = RoundedCornerShape(16.dp)

/**
 * v2.8.8 间距令牌：同级卡片统一 12dp，分区之间 18dp；
 * 普通玻璃卡内边距统一 18dp，紧凑列表卡横 16dp / 纵 14dp。
 * 页面只引用令牌，不再各写 10/14/16/20，避免同屏节奏忽紧忽松。
 */
object AdminSpacing {
    val CardGap = 12.dp
    val SectionGap = 18.dp
    val CardPadding = 18.dp
    val InnerCardPadding = 14.dp
    val CompactCardPaddingHorizontal = 16.dp
    val CompactCardPaddingVertical = 14.dp
}

/** 粉红点缀主色（深色底）；浅色主题在 MainActivity 里用深一号的同色系保证对比度。 */
val AdminPink = Color(0xFFFF8A8A)

/** 氛围光三团光晕（颜色 to 相位角），提到顶层避免每帧重绘时重建列表。 */
private val AMBIENT_ORBS = listOf(
    AdminPink to 0f,
    Color(0xFFFFB86B) to 180f,
    Color(0xFFFF6B9D) to 90f,
)

/**
 * 深灰底上的氛围光：粉红 + 暖黄双光晕缓慢漂移，衬托液态玻璃折射。
 * 不用蓝紫光晕，避免和粉红点缀打架。
 */

@Composable
fun KoiAmbientBackdrop(
    darkTheme: Boolean,
    modifier: Modifier = Modifier,
) {
    // 光晕降帧（v2.8.12 性能）：旧版无限动画量化到整度仍约 10fps，且每帧
    // 全屏 blur + 背景层重录，连带所有玻璃卡片重做 blur/lens，是卡顿主因。
    // 改手动低帧驱动：每 500ms 转 4 度（约 2fps、45 秒一圈），漂移本就缓慢
    // 看不出步进；不可见（切后台）直接停，不空转。
    var rot by remember { mutableFloatStateOf(0f) }
    val resumed = rememberIsResumed()
    LaunchedEffect(resumed) {
        while (resumed) {
            delay(500L)
            rot = (rot + 4f) % 360f
        }
    }
    Canvas(modifier = modifier.fillMaxSize()) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        // 不再叠全屏 blur 图层：径向渐变多加一档色标自己柔边，半径略放大
        // 补偿没有模糊外扩，视觉接近、省掉整屏 RenderEffect。
        val radius = size.maxDimension * 0.46f
        val orbAlpha = if (darkTheme) 0.30f else 0.20f
        AMBIENT_ORBS.forEachIndexed { index, (color, phase) ->
            val angle = Math.toRadians((rot + phase).toDouble())
            val ox = cx + (size.width * 0.30f * cos(angle)).toFloat()
            val oy = cy + (size.height * 0.26f * sin(angle)).toFloat()
            // 第三团粉红光晕小一号、淡一点，只做点缀不抢主体
            val orbRadius = if (index == 2) radius * 0.62f else radius
            val alpha = if (index == 2) orbAlpha * 0.7f else orbAlpha
            drawCircle(
                brush = Brush.radialGradient(
                    0f to color.copy(alpha = alpha),
                    0.45f to color.copy(alpha = alpha * 0.72f),
                    0.75f to color.copy(alpha = alpha * 0.28f),
                    1f to Color.Transparent,
                    center = Offset(ox, oy),
                    radius = orbRadius,
                ),
                radius = orbRadius,
                center = Offset(ox, oy),
            )
        }
    }
}

/**
 * Borderless, restrained liquid-glass surface using Kyant0 Backdrop:
 * clean translucency, subtle specular lens refraction, no white borders and no flashy glow.
 */
fun Modifier.liquidGlass(
    backdrop: Backdrop,
    darkTheme: Boolean,
    shape: Shape = AdminCardShape,
    blurRadius: Dp = 12.dp,
    lensDepth: Dp = 14.dp,
    surfaceAlpha: Float = if (darkTheme) 0.26f else 0.42f,
    tintColor: Color? = null,
): Modifier = this.drawBackdrop(
    backdrop = backdrop,
    shape = { shape },
    effects = {
        vibrancy()
        blur(blurRadius.toPx())
        lens(lensDepth.toPx(), lensDepth.toPx())
    },
    highlight = { Highlight.Default },
    shadow = { Shadow.Default },
    innerShadow = { InnerShadow.Default },
    onDrawSurface = {
        val base = tintColor ?: if (darkTheme) Color(0xFF23232F) else Color(0xFFFFFFFF)
        drawRect(base.copy(alpha = surfaceAlpha))
    },
)

/**
 * Restrained Surface / Tinted Liquid Glass Button (borderless pill).
 */
@Composable
fun LiquidGlassButton(
    onClick: () -> Unit,
    backdrop: Backdrop,
    darkTheme: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color? = null,
    shape: Shape = CircleShape,
    content: @Composable RowScope.() -> Unit,
) {
    val surfaceAlpha = when {
        tint != null && enabled -> if (darkTheme) 0.30f else 0.22f
        tint != null && !enabled -> 0.12f
        else -> if (darkTheme) 0.28f else 0.40f
    }
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .pressBounce(interactionSource, enabled)
            .liquidGlass(
                backdrop = backdrop,
                darkTheme = darkTheme,
                shape = shape,
                blurRadius = 12.dp,
                lensDepth = 12.dp,
                surfaceAlpha = surfaceAlpha,
                tintColor = tint,
            )
            .clip(shape)
            .clickable(interactionSource = interactionSource, indication = LocalIndication.current, enabled = enabled, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

private val navEntries = listOf(
    Triple(AdminTab.MESSAGES, "留言", Icons.Outlined.ChatBubbleOutline),
    Triple(AdminTab.ANNOUNCEMENT, "公告", Icons.Outlined.Campaign),
    Triple(AdminTab.DRIVE, "网盘", Icons.Outlined.Cloud),
    Triple(AdminTab.SETTINGS, "设置", Icons.Outlined.Settings),
)

/**
 * Unified minimal iPhone-style horizontal Liquid Glass Dock for Phones & Portrait Tablets.
 * Contains 4 tabs with a smooth sliding glass pill + a subtle divider + integrated refresh icon.
 */
@Composable
fun LiquidBottomNavDock(
    activeTab: AdminTab,
    loading: Boolean,
    backdrop: Backdrop,
    darkTheme: Boolean,
    onSelectTab: (AdminTab) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val selectedIndex = navEntries.indexOfFirst { it.first == activeTab }.coerceAtLeast(0)
    val bubbleTint = if (darkTheme) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.20f)
    } else {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.13f)
    }
    val dividerColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.14f)

    Row(
        modifier = modifier
            .height(62.dp)
            .liquidGlass(
                backdrop = backdrop,
                darkTheme = darkTheme,
                shape = CircleShape,
                blurRadius = 14.dp,
                lensDepth = 14.dp,
                surfaceAlpha = if (darkTheme) 0.32f else 0.52f,
            )
            .padding(horizontal = 6.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        ) {
            val tabWidth = maxWidth / navEntries.size
            val indicatorTarget = tabWidth * selectedIndex
            val indicatorOffset by animateDpAsState(
                targetValue = indicatorTarget,
                animationSpec = spring(dampingRatio = 0.62f, stiffness = 320f),
                label = "bottom_dock_offset",
            )
            // 移动中按剩余距离拉伸指示器，停下回弹成正圆胶囊（液态感）
            val indicatorStretch = if (tabWidth.value > 0f) {
                1f + ((indicatorTarget - indicatorOffset).value / tabWidth.value)
                    .let { if (it < 0f) -it else it }.coerceIn(0f, 1f) * 0.30f
            } else {
                1f
            }

            Box(
                modifier = Modifier
                    .offset(x = indicatorOffset)
                    .width(tabWidth)
                    .fillMaxHeight()
                    .graphicsLayer { scaleX = indicatorStretch }
                    .clip(CircleShape)
                    .background(bubbleTint),
            )

            Row(modifier = Modifier.fillMaxSize()) {
                navEntries.forEach { (tab, label, icon) ->
                    val selected = activeTab == tab
                    val tint by animateColorAsState(
                        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        animationSpec = tween(250),
                        label = "bottom_dock_tint",
                    )
                    val iconScale by animateFloatAsState(
                        targetValue = if (selected) 1.14f else 1f,
                        animationSpec = spring(dampingRatio = 0.55f, stiffness = 500f),
                        label = "bottom_dock_icon_scale",
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .bouncyClickable(pressedScale = 0.88f) { onSelectTab(tab) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = label,
                            tint = tint,
                            modifier = Modifier
                                .size(20.dp)
                                .graphicsLayer { scaleX = iconScale; scaleY = iconScale },
                        )
                        Text(
                            text = label,
                            fontSize = 10.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = tint,
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .padding(horizontal = 4.dp)
                .width(1.dp)
                .height(24.dp)
                .background(dividerColor),
        )

        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .bouncyClickable(enabled = !loading, pressedScale = 0.82f, onClick = onRefresh),
            contentAlignment = Alignment.Center,
        ) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Icon(
                    imageVector = Icons.Outlined.Refresh,
                    contentDescription = "刷新数据",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/**
 * Unified minimal iPhone-style vertical Liquid Glass Dock placed on the RIGHT edge for Wide Tablets (>= 840dp).
 */
@Composable
fun LiquidTabletRightDock(
    activeTab: AdminTab,
    loading: Boolean,
    backdrop: Backdrop,
    darkTheme: Boolean,
    onSelectTab: (AdminTab) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val selectedIndex = navEntries.indexOfFirst { it.first == activeTab }.coerceAtLeast(0)
    val itemHeight = 56.dp
    val bubbleTint = if (darkTheme) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.20f)
    } else {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.13f)
    }
    val dividerColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.14f)

    Column(
        modifier = modifier
            .width(68.dp)
            .liquidGlass(
                backdrop = backdrop,
                darkTheme = darkTheme,
                shape = RoundedCornerShape(34.dp),
                blurRadius = 14.dp,
                lensDepth = 14.dp,
                surfaceAlpha = if (darkTheme) 0.32f else 0.52f,
            )
            .padding(horizontal = 7.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            val indicatorTargetY = itemHeight * selectedIndex
            val indicatorY by animateDpAsState(
                targetValue = indicatorTargetY,
                animationSpec = spring(dampingRatio = 0.62f, stiffness = 320f),
                label = "right_dock_offset",
            )
            val indicatorStretchY = 1f + ((indicatorTargetY - indicatorY).value / itemHeight.value)
                .let { if (it < 0f) -it else it }.coerceIn(0f, 1f) * 0.30f

            Box(
                modifier = Modifier
                    .offset(y = indicatorY)
                    .fillMaxWidth()
                    .height(itemHeight)
                    .graphicsLayer { scaleY = indicatorStretchY }
                    .clip(RoundedCornerShape(22.dp))
                    .background(bubbleTint),
            )

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                navEntries.forEach { (tab, label, icon) ->
                    val selected = activeTab == tab
                    val tint by animateColorAsState(
                        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        animationSpec = tween(250),
                        label = "right_dock_tint",
                    )
                    val iconScale by animateFloatAsState(
                        targetValue = if (selected) 1.14f else 1f,
                        animationSpec = spring(dampingRatio = 0.55f, stiffness = 500f),
                        label = "right_dock_icon_scale",
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(itemHeight)
                            .clip(RoundedCornerShape(22.dp))
                            .bouncyClickable(pressedScale = 0.88f) { onSelectTab(tab) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = label,
                            tint = tint,
                            modifier = Modifier
                                .size(21.dp)
                                .graphicsLayer { scaleX = iconScale; scaleY = iconScale },
                        )
                        Text(
                            text = label,
                            fontSize = 10.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = tint,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .padding(vertical = 8.dp)
                .width(28.dp)
                .height(1.dp)
                .background(dividerColor),
        )

        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .bouncyClickable(enabled = !loading, pressedScale = 0.82f, onClick = onRefresh),
            contentAlignment = Alignment.Center,
        ) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Icon(
                    imageVector = Icons.Outlined.Refresh,
                    contentDescription = "同步全部数据",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
