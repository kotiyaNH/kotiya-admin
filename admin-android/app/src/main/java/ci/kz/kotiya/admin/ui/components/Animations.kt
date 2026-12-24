package ci.kz.kotiya.admin.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 是否处于前台可见（RESUMED）。循环动画（骨架呼吸、空状态浮动、光晕漂移）
 * 只在可见时跑：切后台/锁屏盖住时停帧，不再白白重绘整页。
 */
@Composable
fun rememberIsResumed(): Boolean {
    val lifecycleOwner = LocalLifecycleOwner.current
    var resumed by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            resumed = when (event) {
                Lifecycle.Event.ON_RESUME -> true
                Lifecycle.Event.ON_PAUSE -> false
                else -> resumed
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return resumed
}

/**
 * 按压缩小、松手弹簧回弹。只做 graphicsLayer 缩放，不影响布局，
 * 液态玻璃 backdrop 结构不变。
 */
@Composable
fun Modifier.pressBounce(
    interactionSource: InteractionSource,
    enabled: Boolean = true,
    pressedScale: Float = 0.94f,
    tilt: Boolean = false,
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) pressedScale else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 500f),
        label = "press_bounce_scale",
    )
    // 卡片按压倾斜：按下时顶边向后倒 5 度，松手弹簧回正（仅卡片开，小按钮不开）
    val tiltDegrees by animateFloatAsState(
        targetValue = if (tilt && pressed && enabled) -5f else 0f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = 500f),
        label = "press_tilt",
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
        rotationX = tiltDegrees
        cameraDistance = 12f * density
    }
}

/**
 * 卡片逐张错落入场：按 index 延迟后淡入 + 上浮。
 * 用 graphicsLayer 做 alpha/位移，入场前也占布局空间，列表不跳动。
 * 延迟封顶，避免长列表后面的卡片等太久。
 */
@Composable
fun StaggerEntrance(
    index: Int,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    var started by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(index.coerceIn(0, 10) * 45L)
        started = true
    }
    val progress by animateFloatAsState(
        targetValue = if (started) 1f else 0f,
        animationSpec = tween(durationMillis = 350),
        label = "stagger_entrance",
    )
    val risePx = with(LocalDensity.current) { 24.dp.toPx() }
    Box(
        modifier = modifier.graphicsLayer {
            alpha = progress
            translationY = (1f - progress) * risePx
        },
    ) {
        content()
    }
}

/**
 * 一步到位的按压回弹点击：自带 interactionSource，缩放 + 水波纹一起。
 * 给卡片、Dock 项、主题选项等裸 clickable 用，省得每处手写三件套。
 */
@Composable
fun Modifier.bouncyClickable(
    enabled: Boolean = true,
    pressedScale: Float = 0.97f,
    tilt: Boolean = false,
    onClick: () -> Unit,
): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    return this
        .pressBounce(interactionSource, enabled, pressedScale, tilt)
        .clickable(
            interactionSource = interactionSource,
            indication = LocalIndication.current,
            enabled = enabled,
            onClick = onClick,
        )
}

/** 图标按钮版按压回弹（删除/关闭/刷新/眼睛等小按钮，缩放更明显一点）。 */
@Composable
fun BounceIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    IconButton(
        onClick = onClick,
        modifier = modifier.pressBounce(interactionSource, enabled, pressedScale = 0.82f),
        enabled = enabled,
        interactionSource = interactionSource,
        content = content,
    )
}

/** 文字按钮版按压回弹（同步/取消/删除确认等）。 */
@Composable
fun BounceTextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    TextButton(
        onClick = onClick,
        modifier = modifier.pressBounce(interactionSource, enabled, pressedScale = 0.9f),
        enabled = enabled,
        interactionSource = interactionSource,
        content = content,
    )
}

/**
 * 带缩放弹出/收起动画的确认对话框（替代无动画的 AlertDialog）。
 * 点确认/取消/外部/返回键都先播缩小淡出，再回调上层。
 */
@Composable
fun AnimatedAlertDialog(
    title: String,
    text: String,
    confirmText: String,
    confirmColor: Color = MaterialTheme.colorScheme.primary,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    var closing by remember { mutableStateOf(false) }
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val scope = rememberCoroutineScope()
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose {
            // 若在 170ms 收起动画期间被旋转/切页卸载，仍立即执行已确认的操作，不静默吞掉
            val pending = pendingAction
            pendingAction = null
            pending?.invoke()
        }
    }
    fun close(action: () -> Unit) {
        if (closing) return
        closing = true
        pendingAction = action
        scope.launch {
            delay(170)
            val pending = pendingAction
            pendingAction = null
            pending?.invoke()
        }
    }
    Dialog(onDismissRequest = { close(onDismiss) }) {
        val dialogState = remember { MutableTransitionState(false) }
        LaunchedEffect(closing) {
            dialogState.targetState = !closing
        }
        AnimatedVisibility(
            visibleState = dialogState,
            enter = fadeIn(tween(180)) +
                scaleIn(spring(dampingRatio = 0.72f, stiffness = 420f), initialScale = 0.88f),
            exit = fadeOut(tween(150)) + scaleOut(tween(160), targetScale = 0.9f),
            label = "animated_dialog",
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
                shadowElevation = 10.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 16.dp)) {
                    Text(title, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text,
                        fontSize = 14.sp,
                        lineHeight = 21.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(20.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BounceTextButton(onClick = { close(onDismiss) }) {
                            Text("取消", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.width(8.dp))
                        // 最终确认是危险操作层级最高的一步：淡红底 + 红字，和取消拉开
                        BounceTextButton(
                            onClick = { close(onConfirm) },
                            modifier = Modifier.background(
                                confirmColor.copy(alpha = 0.14f),
                                CircleShape,
                            ),
                        ) {
                            Text(confirmText, color = confirmColor, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

/**
 * 首次组合就播 enter 动画的 AnimatedVisibility（visible=true 初值不会播）。
 * 给 Dock 入场等「出现即动画」场景用。
 */
@Composable
fun EntranceVisibility(
    enter: EnterTransition,
    modifier: Modifier = Modifier,
    label: String = "entrance",
    content: @Composable () -> Unit,
) {
    val state = remember { MutableTransitionState(false) }
    state.targetState = true
    AnimatedVisibility(
        visibleState = state,
        enter = enter,
        exit = ExitTransition.None,
        modifier = modifier,
        label = label,
        content = { content() },
    )
}

/**
 * 数字滚动：[value] 变化时从当前显示值平滑滚动到新值（负数同样适用）。
 * 首次组合直接显示 [value]，不从 0 起滚；动画只重组这一颗 Text。
 */
@Composable
fun RollingNumberText(value: Int, modifier: Modifier = Modifier, fontSize: TextUnit = 14.sp, fontWeight: FontWeight = FontWeight.Normal, color: Color = Color.Unspecified) {
    val animatedValue by animateIntAsState(
        targetValue = value,
        animationSpec = tween(durationMillis = 450),
        label = "rolling_number",
    )
    Text(
        text = animatedValue.toString(),
        modifier = modifier,
        fontSize = fontSize,
        fontWeight = fontWeight,
        color = color,
        maxLines = 1,
    )
}

/**
 * 骨架屏：每行一个圆形头像占位 + 两条圆角条，整体呼吸式透明度动画。
 * alpha 只在 graphicsLayer（draw 阶段）读取，不触发重组；
 * 颜色取主题 onSurfaceVariant 低透明度，深浅色主题都适配。
 */
@Composable
fun SkeletonRows(rows: Int = 3, modifier: Modifier = Modifier) {
    // 不可见（切后台）时停呼吸动画：alpha 固定中值，不再每帧重绘
    val resumed = rememberIsResumed()
    // 不可见时根本不创建无限动画，不占帧时钟
    val animatedAlpha = if (resumed) {
        rememberInfiniteTransition(label = "skeleton_shimmer").animateFloat(
            initialValue = 0.45f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 900),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "skeleton_alpha",
        )
    } else {
        null
    }
    val placeholderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.18f)
    Column(
        modifier = modifier.graphicsLayer { alpha = animatedAlpha?.value ?: 0.7f },
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        repeat(rows.coerceAtLeast(0)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(placeholderColor, CircleShape),
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.45f)
                            .height(14.dp)
                            .background(placeholderColor, RoundedCornerShape(7.dp)),
                    )
                    Spacer(Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.8f)
                            .height(12.dp)
                            .background(placeholderColor, RoundedCornerShape(6.dp)),
                    )
                }
            }
        }
    }
}

/**
 * 空状态：居中图标（可选，主色淡粉圆底）+ 标题 + 副标题，入场淡入上浮。
 * [modifier] 给 fillMaxSize 时整体居中，只给 wrap 尺寸时按内容大小排布。
 */
@Composable
fun EmptyStateView(title: String, modifier: Modifier = Modifier, subtitle: String? = null, icon: ImageVector? = null) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        StaggerEntrance(index = 0) {
            Column(
                modifier = Modifier.padding(horizontal = 32.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                if (icon != null) {
                    // 空状态图标缓慢上下浮动 + 微呼吸；不可见时冻结，不空转帧
                    val resumed = rememberIsResumed()
                    // 不可见时不创建无限动画，图标静止
                    val floatStates = if (resumed) {
                        val floatTransition = rememberInfiniteTransition(label = "empty_float")
                        floatTransition.animateFloat(
                            initialValue = -4f,
                            targetValue = 4f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(durationMillis = 1600, easing = FastOutSlowInEasing),
                                repeatMode = RepeatMode.Reverse,
                            ),
                            label = "empty_float_offset",
                        ) to floatTransition.animateFloat(
                            initialValue = 1f,
                            targetValue = 1.05f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(durationMillis = 1600, easing = FastOutSlowInEasing),
                                repeatMode = RepeatMode.Reverse,
                            ),
                            label = "empty_float_scale",
                        )
                    } else {
                        null
                    }
                    Box(
                        modifier = Modifier
                            .graphicsLayer {
                                translationY = (floatStates?.first?.value ?: 0f) * density
                                val s = floatStates?.second?.value ?: 1f
                                scaleX = s
                                scaleY = s
                            }
                            .size(64.dp)
                            .background(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            modifier = Modifier.size(30.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                }
                Text(
                    text = title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
                if (!subtitle.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = subtitle,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

/**
 * 下拉刷新容器：material3 官方 PullToRefreshBox（1.3.0 起提供，
 * 本项目 BOM 2024.12.01 对应 material3 1.3.1），默认指示器。
 * [content] 应为可滚动布局（LazyColumn / verticalScroll）；
 * 调用方需在 [onRefresh] 里尽快把 [isRefreshing] 置 true，指示器才不会闪退。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PullRefreshContainer(isRefreshing: Boolean, onRefresh: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val state = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier,
        state = state,
    ) {
        content()
    }
}
