package ci.kz.kotiya.admin.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.togetherWith
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideOutHorizontally
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import ci.kz.kotiya.admin.BuildConfig
import ci.kz.kotiya.admin.data.AdminDataParser
import ci.kz.kotiya.admin.data.AdminTab
import ci.kz.kotiya.admin.data.DriveCategory
import ci.kz.kotiya.admin.data.DriveFile
import ci.kz.kotiya.admin.data.formatBytes
import ci.kz.kotiya.admin.data.GuestMessage
import ci.kz.kotiya.admin.data.OperationLogEntry
import ci.kz.kotiya.admin.data.ServerAuditEntry
import ci.kz.kotiya.admin.data.PreviewKind
import ci.kz.kotiya.admin.data.SiteAccount
import ci.kz.kotiya.admin.data.ThemeMode
import ci.kz.kotiya.admin.ui.components.AdminCardShape
import ci.kz.kotiya.admin.ui.components.AdminInnerShape
import ci.kz.kotiya.admin.ui.components.AdminLargeCardShape
import ci.kz.kotiya.admin.ui.components.AdminSpacing
import ci.kz.kotiya.admin.ui.components.AnimatedAlertDialog
import ci.kz.kotiya.admin.ui.components.BounceIconButton
import ci.kz.kotiya.admin.ui.components.BounceTextButton
import ci.kz.kotiya.admin.ui.components.bouncyClickable
import ci.kz.kotiya.admin.ui.components.EmptyStateView
import ci.kz.kotiya.admin.ui.components.LiquidGlassButton
import ci.kz.kotiya.admin.ui.components.PullRefreshContainer
import ci.kz.kotiya.admin.ui.components.RollingNumberText
import ci.kz.kotiya.admin.ui.components.SkeletonRows
import ci.kz.kotiya.admin.ui.components.StaggerEntrance
import ci.kz.kotiya.admin.ui.components.pressBounce
import ci.kz.kotiya.admin.ui.components.rememberIsResumed
import ci.kz.kotiya.admin.ui.components.liquidGlass
import com.kyant.backdrop.Backdrop
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Calendar
import java.util.Locale

enum class WindowTier { COMPACT, MEDIUM, EXPANDED }

/** Set<Int> 的 rememberSaveable 保存器（横竖屏/切页后恢复批量选择）。 */
private val intSetSaver = listSaver<Set<Int>, Int>(
    save = { it.toList() },
    restore = { it.toSet() },
)

/** Set<String> 的 rememberSaveable 保存器（横竖屏/切页后恢复批量选择）。 */
private val stringSetSaver = listSaver<Set<String>, String>(
    save = { it.toList() },
    restore = { it.toSet() },
)

/** 限量读流：超过 limit 返回 null，不把超大文件整份读进内存。 */
private fun readBytesLimited(input: InputStream, limit: Int): ByteArray? {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(16 * 1024)
    var total = 0
    while (true) {
        val read = input.read(buffer)
        if (read < 0) break
        total += read
        if (total > limit) return null
        out.write(buffer, 0, read)
    }
    return out.toByteArray()
}

/**
 * 按显示尺寸采样解码：先只读 bounds 算 inSampleSize，再正式解码，
 * 大图（如几千万像素）不会按原尺寸分配内存导致 OOM。
 * 解码结果长宽约为目标尺寸的 1~2 倍，足够显示清晰度。
 */
private fun decodeSampledBitmap(bytes: ByteArray, maxWidth: Int, maxHeight: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sampleSize = 1
    // 任一维度超目标就继续采样：旧条件要求宽高同时满足，极端长宽比图
    // （如 100000x100 全景/长图）会 sampleSize=1 原尺寸解码直接 OOM。
    // 同时封顶解码总像素（约 400 万，ARGB 约 16MB），双保险。
    val maxPixels = 4_000_000L
    while (true) {
        val nextWidth = bounds.outWidth / (sampleSize * 2)
        val nextHeight = bounds.outHeight / (sampleSize * 2)
        val fitsTarget = nextWidth < maxWidth && nextHeight < maxHeight
        val pixelsAfter = (bounds.outWidth / sampleSize).toLong() *
            (bounds.outHeight / sampleSize).toLong()
        if (fitsTarget && pixelsAfter <= maxPixels) break
        // 防 sampleSize 无限翻倍溢出：采样后任一维度到 1 就停
        if (nextWidth < 1 && nextHeight < 1) break
        sampleSize *= 2
    }
    val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    return try {
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    } catch (e: OutOfMemoryError) {
        // 内存紧张时解码失败按无图处理，不让预览/头像把 App 带崩
        null
    }
}

@Composable
private fun glassFieldColors() = TextFieldDefaults.colors(
    focusedContainerColor = Color.Transparent,
    unfocusedContainerColor = Color.Transparent,
    disabledContainerColor = Color.Transparent,
    focusedIndicatorColor = Color.Transparent,
    unfocusedIndicatorColor = Color.Transparent,
    disabledIndicatorColor = Color.Transparent,
)

@Composable
private fun InnerTonalPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    busy: Boolean = false,
    containerColor: Color = MaterialTheme.colorScheme.primary.copy(alpha = 0.26f),
    contentColor: Color = MaterialTheme.colorScheme.primary,
    leadingIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .pressBounce(interactionSource, enabled && !busy)
            .height(48.dp)
            .clip(CircleShape)
            .background(if (enabled) containerColor else containerColor.copy(alpha = 0.12f))
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                enabled = enabled && !busy,
                onClick = onClick,
            )
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (busy) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = contentColor)
        } else {
            if (leadingIcon != null) {
                Icon(leadingIcon, contentDescription = null, tint = contentColor, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
            }
            Text(text = text, color = contentColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** 分区标题：粉红竖条 + 大标题，全页统一（留言/公告/网盘/设置）。 */
@Composable
private fun SectionTitle(
    title: String,
    subtitle: String? = null,
    accentColor: Color = MaterialTheme.colorScheme.primary,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(20.dp)
                .clip(CircleShape)
                .background(accentColor),
        )
        Spacer(Modifier.width(10.dp))
        Column {
            Text(title, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
            if (subtitle != null) {
                Text(
                    subtitle,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * 网盘分类头（同步 iOS 分类/注解/折叠，保留安卓粉色竖条语言）：
 * 标题 + 个数·大小 + 中文注解，点按展开/收起；学习/媒体/系统/回收站默认折叠。
 */
@Composable
private fun DriveCategoryHeader(
    category: DriveCategory,
    files: List<DriveFile>,
    expanded: Boolean,
    onToggle: () -> Unit,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .bouncyClickable(pressedScale = 0.99f, onClick = onToggle)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(20.dp)
                .clip(CircleShape)
                .background(accentColor),
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "${category.label} · ${files.size} 个 · ${formatBytes(files.sumOf { it.sizeBytes })}",
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                category.note,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (trailing != null) trailing()
        Text(
            if (expanded) "收起" else "展开",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Icon(
            Icons.Filled.ExpandMore,
            contentDescription = if (expanded) "收起${category.label}" else "展开${category.label}",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .size(20.dp)
                .graphicsLayer { rotationZ = if (expanded) 180f else 0f },
        )
    }
}

/** 卡片内标题：粉红小竖条 + 标题，和分区标题同语言、小一号。 */
@Composable
private fun CardTitle(title: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(16.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary),
        )
        Spacer(Modifier.width(8.dp))
        Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun LoginScreen(
    initialEmail: String,
    busy: Boolean,
    tier: WindowTier,
    backdrop: Backdrop,
    darkTheme: Boolean,
    onLogin: (String, String) -> Unit,
) {
    if (tier == WindowTier.EXPANDED) {
        // 平板宽屏：左品牌 + 右登录卡双栏
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 72.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(64.dp),
        ) {
            StaggerEntrance(0, modifier = Modifier.weight(1f)) {
            Column(
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(168.dp)
                        .clip(AdminLargeCardShape)
                        .background(Color(0xFF3A0D0D)),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("K", fontSize = 52.sp, fontWeight = FontWeight.Black, color = Color(0xFFDDDDDD))
                            // 齿轮只在前台可见时转，不可见静止不占帧
                            val gearResumed = rememberIsResumed()
                            val gearRotationState = if (gearResumed) {
                                rememberInfiniteTransition(label = "login_gear")
                                    .animateFloat(
                                        initialValue = 0f,
                                        targetValue = 360f,
                                        animationSpec = infiniteRepeatable(
                                            tween(durationMillis = 14_000, easing = LinearEasing),
                                        ),
                                        label = "login_gear_rotation",
                                    )
                            } else {
                                null
                            }
                            Icon(
                                imageVector = Icons.Filled.Settings,
                                contentDescription = null,
                                tint = Color(0xFFFF8A8A),
                                modifier = Modifier
                                    .size(44.dp)
                                    .graphicsLayer { rotationZ = gearRotationState?.value ?: 0f },
                            )
                            Text(".", fontSize = 52.sp, fontWeight = FontWeight.Black, color = Color(0xFFDDDDDD))
                        }
                        Text("TIYA.", fontSize = 40.sp, fontWeight = FontWeight.Black, color = Color(0xFFFF8A8A))
                    }
                }
                Text("kotiya 管理", fontSize = 40.sp, fontWeight = FontWeight.Bold)
                Text(
                    "留言 · 公告 · 网盘",
                    fontSize = 17.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            }
            StaggerEntrance(1) {
            LoginCard(
                initialEmail = initialEmail,
                busy = busy,
                backdrop = backdrop,
                darkTheme = darkTheme,
                onLogin = onLogin,
                modifier = Modifier.width(460.dp),
            )
            }
        }
    } else {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            StaggerEntrance(0) {
            LoginCard(
                initialEmail = initialEmail,
                busy = busy,
                backdrop = backdrop,
                darkTheme = darkTheme,
                onLogin = onLogin,
                modifier = Modifier
                    .widthIn(max = 460.dp)
                    .fillMaxWidth(),
            )
            }
        }
    }
}

@Composable
private fun LoginCard(
    initialEmail: String,
    busy: Boolean,
    backdrop: Backdrop,
    darkTheme: Boolean,
    onLogin: (String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 邮箱/显隐横竖屏不丢；密码不进 savedInstanceState，避免明文落 Bundle
    var email by rememberSaveable(initialEmail, key = "login_email") { mutableStateOf(initialEmail) }
    var password by remember { mutableStateOf("") }
    var showPassword by rememberSaveable(key = "login_show_password") { mutableStateOf(false) }

    Column(
        modifier = modifier
            .liquidGlass(backdrop, darkTheme, shape = AdminLargeCardShape, blurRadius = 12.dp, lensDepth = 16.dp)
            .padding(28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("管理员登录", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(
            "使用 Supabase 管理员账号登录，以管理 kotiya.kz.ci 留言与公告。",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        val fieldBg = if (darkTheme) Color.White.copy(alpha = 0.08f) else Color(0xFF0E1726).copy(alpha = 0.06f)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(AdminInnerShape)
                .background(fieldBg),
        ) {
            TextField(
                value = email,
                onValueChange = { email = it },
                placeholder = { Text("管理员邮箱") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Email,
                    imeAction = ImeAction.Next,
                ),
                colors = glassFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(AdminInnerShape)
                .background(fieldBg),
        ) {
            TextField(
                value = password,
                onValueChange = { password = it },
                placeholder = { Text("密码") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(
                    onDone = {
                        if (email.isNotBlank() && password.isNotEmpty() && !busy) {
                            onLogin(email.trim(), password)
                        }
                    },
                ),
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    BounceIconButton(onClick = { showPassword = !showPassword }) {
                        AnimatedContent(
                            targetState = showPassword,
                            transitionSpec = {
                                (fadeIn(tween(180)) + scaleIn(tween(200), initialScale = 0.7f))
                                    .togetherWith(fadeOut(tween(120)) + scaleOut(tween(140), targetScale = 0.7f))
                            },
                            label = "password_eye",
                        ) { visible ->
                            Icon(
                                imageVector = if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = if (visible) "隐藏密码" else "显示密码",
                            )
                        }
                    }
                },
                colors = glassFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(Modifier.height(4.dp))

        InnerTonalPillButton(
            text = "登录",
            enabled = email.isNotBlank() && password.isNotEmpty(),
            busy = busy,
            containerColor = MaterialTheme.colorScheme.primary.copy(alpha = if (darkTheme) 0.34f else 0.22f),
            contentColor = if (darkTheme) Color.White else MaterialTheme.colorScheme.primary,
            onClick = { onLogin(email.trim(), password) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
fun MessagesScreen(
    messages: List<GuestMessage>,
    announcement: String,
    announcementKnown: Boolean = true,
    announcementError: String? = null,
    loading: Boolean,
    loadError: String? = null,
    tier: WindowTier,
    backdrop: Backdrop,
    darkTheme: Boolean,
    onDelete: (GuestMessage, (Boolean) -> Unit) -> Unit,
    onDeleteBatch: (List<GuestMessage>, (List<Int>, List<Int>) -> Unit) -> Unit =
        { _, callback -> callback(emptyList(), emptyList()) },
    onSnack: (String) -> Unit,
    onRefresh: () -> Unit = {},
) {
    // 搜索/选择/展开详情横竖屏不丢（rememberSaveable）；删除中状态不保存，
    // 否则切页回来 busy 永远清不掉（回调写的是旧组合的状态）
    var query by rememberSaveable { mutableStateOf("") }
    // 批量删除：选择模式 + 已选 id 集合
    var selectionMode by rememberSaveable { mutableStateOf(false) }
    var selectedIds by rememberSaveable(stateSaver = intSetSaver) {
        mutableStateOf<Set<Int>>(emptySet())
    }
    var pendingBatchDelete by remember { mutableStateOf(false) }
    var batchBusy by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<GuestMessage?>(null) }
    // 删除中集合：卡片播滑动收缩动画且不可再点选（数据由上层移除后清理）
    var deletingIds by remember { mutableStateOf<Set<Int>>(emptySet()) }
    // 入列前按 id 去重：重复 id 会让 LazyColumn 的 key 冲突直接崩溃
    val uniqueMessages = remember(messages) { messages.distinctBy { it.id } }
    val filtered = remember(uniqueMessages, query) {
        AdminDataParser.filterMessages(uniqueMessages, query)
    }
    var selectedId by rememberSaveable { mutableStateOf<Int?>(null) }
    // 不 remember：App 跨零点开着时「今日」要跟着日期走，不能冻在打开那天
    val todayPrefix = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    val todayCount = remember(uniqueMessages, todayPrefix) { AdminDataParser.countTodayMessages(uniqueMessages, todayPrefix) }

    LaunchedEffect(filtered) {
        if (tier == WindowTier.EXPANDED && filtered.isNotEmpty()) {
            if (selectedId == null || filtered.none { it.id == selectedId }) {
                selectedId = filtered.first().id
            }
        }
    }

    val selectedMessage = remember(filtered, selectedId) {
        filtered.firstOrNull { it.id == selectedId } ?: filtered.firstOrNull()
    }

    // 选择集合随搜索对账：被过滤掉的不可见项自动剔除，
    // 避免「已选数对不上当前列表、确认后把看不见的也删了」；
    // 刷新后已不存在的 id 一并清掉。删除进行中不对账，免得动到在途选择。
    LaunchedEffect(filtered, batchBusy) {
        if (!batchBusy && selectedIds.isNotEmpty()) {
            val visibleIds = filtered.map { it.id }.toSet()
            val reconciled = selectedIds intersect visibleIds
            if (reconciled != selectedIds) selectedIds = reconciled
        }
    }
    // 服务端单次最多拉 200 条（SupabaseClient limit=200），达到上限可能还有更早的没加载
    val messagesTruncated = uniqueMessages.size >= 200

    if (tier == WindowTier.EXPANDED) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // Left Master Pane: Search + Message list
            Column(
                modifier = Modifier
                    .weight(0.45f)
                    .fillMaxHeight(),
            ) {
                MessageSearchPill(
                    query = query,
                    onQueryChange = { query = it },
                    backdrop = backdrop,
                    darkTheme = darkTheme,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = if (query.isBlank()) "共 ${uniqueMessages.size} 条留言" else "匹配 ${filtered.size} / ${uniqueMessages.size} 条留言",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 6.dp, bottom = 10.dp),
                )
                if (messagesTruncated) {
                    Text(
                        text = "已达到单次加载上限 200 条，可能还有更早的留言未显示；" +
                            "搜索、导出和批量删除只针对已加载的这 200 条。",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(start = 6.dp, bottom = 10.dp),
                    )
                }
                BatchDeleteBar(
                    selectionMode = selectionMode,
                    selectedCount = selectedIds.size,
                    totalCount = filtered.size,
                    busy = batchBusy,
                    onToggleMode = {
                        selectionMode = !selectionMode
                        if (!selectionMode) selectedIds = emptySet()
                    },
                    onSelectAll = {
                        selectedIds = filtered.filterNot { it.id in deletingIds }
                            .map { it.id }.toSet()
                    },
                    onDeleteSelected = { pendingBatchDelete = true },
                )
                if (filtered.isEmpty() && loading) {
                    LoadingGlassBox(text = "留言加载中…", backdrop = backdrop, darkTheme = darkTheme)
                } else if (filtered.isEmpty()) {
                    PullRefreshContainer(
                        isRefreshing = loading,
                        onRefresh = onRefresh,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState()),
                        ) {
                            EmptyGlassBox(
                                text = when {
                                    loadError != null && query.isBlank() -> "加载失败"
                                    query.isBlank() -> "暂无留言"
                                    else -> "未找到「$query」"
                                },
                                subtitle = when {
                                    loadError != null && query.isBlank() -> "$loadError，下拉重试"
                                    query.isBlank() -> "下拉刷新"
                                    else -> "换个关键词试试"
                                },
                                backdrop = backdrop,
                                darkTheme = darkTheme,
                                icon = Icons.Filled.ChatBubble,
                            )
                        }
                    }
                } else {
                    PullRefreshContainer(
                        isRefreshing = loading,
                        onRefresh = onRefresh,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(AdminSpacing.CardGap),
                        contentPadding = PaddingValues(bottom = 28.dp),
                    ) {
                        itemsIndexed(filtered, key = { _, msg -> msg.id }) { index, msg ->
                            AnimatedVisibility(
                                visible = msg.id !in deletingIds,
                                exit = shrinkVertically(tween(300)) + fadeOut(tween(250)) +
                                    slideOutHorizontally(tween(300)) { it / 3 },
                                modifier = Modifier.animateItem(),
                            ) {
                                StaggerEntrance(index) {
                                    MessageGlassCard(
                                        message = msg,
                                        selected = selectedMessage?.id == msg.id,
                                        compactPreview = true,
                                        backdrop = backdrop,
                                        darkTheme = darkTheme,
                                        selectionMode = selectionMode,
                                        checked = msg.id in selectedIds,
                                        onClick = {
                                            // 删除中/批量删除中：卡片不可点选，防选择被在途回调覆盖
                                            if (!batchBusy && msg.id !in deletingIds) {
                                                if (selectionMode) {
                                                    selectedIds = if (msg.id in selectedIds) {
                                                        selectedIds - msg.id
                                                    } else {
                                                        selectedIds + msg.id
                                                    }
                                                } else {
                                                    selectedId = msg.id
                                                }
                                            }
                                        },
                                        onDeleteClick = {
                                            if (!batchBusy && msg.id !in deletingIds) {
                                                pendingDelete = msg
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                    }
                }
            }

            // Right Detail & Site Overview Pane
            Column(
                modifier = Modifier
                    .weight(0.55f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(AdminSpacing.SectionGap),
            ) {
                StaggerEntrance(0) {
                MessageDetailGlassPanel(
                    message = selectedMessage,
                    backdrop = backdrop,
                    darkTheme = darkTheme,
                    onCopy = { text ->
                        onSnack("已复制留言内容")
                    },
                    onDeleteClick = { msg ->
                        if (!batchBusy && msg.id !in deletingIds) pendingDelete = msg
                    },
                )
                }

                StaggerEntrance(1) {
                SiteOverviewGlassCard(
                    totalMessages = uniqueMessages.size,
                    todayMessages = todayCount,
                    announcement = announcement,
                    announcementKnown = announcementKnown,
                    announcementError = announcementError,
                    backdrop = backdrop,
                    darkTheme = darkTheme,
                )
                }
            }
        }
    } else {
        // Phone & Portrait Tablet single-pane (centered on Medium)
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = if (tier == WindowTier.MEDIUM) 680.dp else 1000.dp)
                    .fillMaxSize()
                    .padding(horizontal = 20.dp),
            ) {
                MessageSearchPill(
                    query = query,
                    onQueryChange = { query = it },
                    backdrop = backdrop,
                    darkTheme = darkTheme,
                )
                Spacer(Modifier.height(10.dp))
                if (query.isBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(start = 6.dp, bottom = 10.dp),
                    ) {
                        Text("共 ", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        RollingNumberText(
                            value = uniqueMessages.size,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(" 条留言 · 今日 +", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        RollingNumberText(
                            value = todayCount,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    Text(
                        text = "匹配 ${filtered.size} / ${uniqueMessages.size} 条留言",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 6.dp, bottom = 10.dp),
                    )
                }
                if (messagesTruncated) {
                    Text(
                        text = "已达到单次加载上限 200 条，可能还有更早的留言未显示；" +
                            "搜索、导出和批量删除只针对已加载的这 200 条。",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(start = 6.dp, bottom = 10.dp),
                    )
                }
                BatchDeleteBar(
                    selectionMode = selectionMode,
                    selectedCount = selectedIds.size,
                    totalCount = filtered.size,
                    busy = batchBusy,
                    onToggleMode = {
                        selectionMode = !selectionMode
                        if (!selectionMode) selectedIds = emptySet()
                    },
                    onSelectAll = {
                        selectedIds = filtered.filterNot { it.id in deletingIds }
                            .map { it.id }.toSet()
                    },
                    onDeleteSelected = { pendingBatchDelete = true },
                )
                if (filtered.isEmpty() && loading) {
                    LoadingGlassBox(text = "留言加载中…", backdrop = backdrop, darkTheme = darkTheme)
                } else if (filtered.isEmpty()) {
                    PullRefreshContainer(
                        isRefreshing = loading,
                        onRefresh = onRefresh,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState()),
                        ) {
                            EmptyGlassBox(
                                text = when {
                                    loadError != null && query.isBlank() -> "加载失败"
                                    query.isBlank() -> "暂无留言"
                                    else -> "未找到「$query」"
                                },
                                subtitle = when {
                                    loadError != null && query.isBlank() -> "$loadError，下拉重试"
                                    query.isBlank() -> "下拉刷新"
                                    else -> "换个关键词试试"
                                },
                                backdrop = backdrop,
                                darkTheme = darkTheme,
                                icon = Icons.Filled.ChatBubble,
                            )
                        }
                    }
                } else {
                    PullRefreshContainer(
                        isRefreshing = loading,
                        onRefresh = onRefresh,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(AdminSpacing.CardGap),
                        contentPadding = PaddingValues(bottom = 112.dp),
                    ) {
                        itemsIndexed(filtered, key = { _, msg -> msg.id }) { index, msg ->
                            AnimatedVisibility(
                                visible = msg.id !in deletingIds,
                                exit = shrinkVertically(tween(300)) + fadeOut(tween(250)) +
                                    slideOutHorizontally(tween(300)) { it / 3 },
                                modifier = Modifier.animateItem(),
                            ) {
                                StaggerEntrance(index) {
                                    MessageGlassCard(
                                        message = msg,
                                        selected = false,
                                        compactPreview = false,
                                        backdrop = backdrop,
                                        darkTheme = darkTheme,
                                        selectionMode = selectionMode,
                                        checked = msg.id in selectedIds,
                                        onClick = if (selectionMode) {
                                            {
                                                if (!batchBusy && msg.id !in deletingIds) {
                                                    selectedIds = if (msg.id in selectedIds) {
                                                        selectedIds - msg.id
                                                    } else {
                                                        selectedIds + msg.id
                                                    }
                                                }
                                            }
                                        } else {
                                            null
                                        },
                                        onDeleteClick = {
                                            if (!batchBusy && msg.id !in deletingIds) {
                                                pendingDelete = msg
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                    }
                }
            }
        }
    }

    if (pendingBatchDelete) {
        AnimatedAlertDialog(
            title = "删掉选中的 ${selectedIds.size} 条留言？",
            text = "删除后网站上所有人都会同步消失。失败的会留在列表里并提示。",
            confirmText = "批量删除",
            confirmColor = MaterialTheme.colorScheme.error,
            onConfirm = {
                pendingBatchDelete = false
                // 只删当前可见且选中的（不可见项已在搜索对账时剔除，这里再兜底），
                // 且不含已在删除中的
                val targets = filtered.filter {
                    it.id in selectedIds && it.id !in deletingIds
                }
                if (targets.isEmpty()) {
                    selectionMode = false
                    selectedIds = emptySet()
                } else {
                    batchBusy = true
                    deletingIds = deletingIds + targets.map { it.id }
                    // 立即派发给上层（MainActivity 的 sessionScope，不随切页取消）：
                    // 原先 scope.launch { delay(320); ... } 在动画等待期切页会被
                    // 取消，确认了却没删。删除动画由 deletingIds 驱动，数据要等
                    // 服务端逐条删完才移除，动画照常播完。
                    onDeleteBatch(targets) { successIds, failedIds ->
                        batchBusy = false
                        // 成功/失败都清出删除集合：成功的已从列表移除，
                        // 失败的卡片放回来并保持选中，方便重试；
                        // 不清成功项会让同 id 新留言永久不可见
                        deletingIds = deletingIds - successIds.toSet() - failedIds.toSet()
                        selectedIds = failedIds.toSet()
                        if (failedIds.isEmpty()) selectionMode = false
                    }
                }
            },
            onDismiss = { pendingBatchDelete = false },
        )
    }

    pendingDelete?.let { msg ->
        AnimatedAlertDialog(
            title = "删掉这条留言？",
            // 正文截断显示：超长留言会把弹窗撑出屏幕（横屏尤其），删的仍是整条
            text = "${msg.displayName}：${msg.text.take(300)}" +
                (if (msg.text.length > 300) "…" else "") +
                "\n\n删除后网站同步消失。",
            confirmText = "删除",
            confirmColor = MaterialTheme.colorScheme.error,
            onConfirm = {
                pendingDelete = null
                deletingIds = deletingIds + msg.id
                selectedIds = selectedIds - msg.id
                // 立即派发（理由同批量删除）：切页不丢删除
                // 服务端删失败就把卡片放回来，不再一直隐藏到重进页面
                onDelete(msg) {
                    // 无论成败都清出删除集合（成功时数据已移除，不会闪回）
                    deletingIds = deletingIds - msg.id
                }
            },
            onDismiss = { pendingDelete = null },
        )
    }
}

/** 批量删除工具条：留言页与网盘页共用。非选择模式只露一个「批量删除」入口。 */
@Composable
private fun BatchDeleteBar(
    selectionMode: Boolean,
    selectedCount: Int,
    totalCount: Int,
    busy: Boolean,
    onToggleMode: () -> Unit,
    onSelectAll: () -> Unit,
    onDeleteSelected: () -> Unit,
) {
    if (totalCount == 0 && !selectionMode) return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 6.dp, bottom = AdminSpacing.CardGap),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (!selectionMode) {
            // 入口只是进选择模式，还没删任何东西：中性色，不抢红色层级
            BounceTextButton(onClick = onToggleMode, enabled = !busy) {
                Icon(
                    Icons.Filled.DeleteOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    "批量删除",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            Text(
                "已选 $selectedCount / $totalCount",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            BounceTextButton(onClick = onSelectAll, enabled = !busy) {
                Text("全选", fontSize = 13.sp)
            }
            BounceTextButton(
                onClick = onDeleteSelected,
                enabled = !busy && selectedCount > 0,
            ) {
                Text(
                    if (busy) "删除中…" else "删除选中",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            BounceTextButton(onClick = onToggleMode, enabled = !busy) {
                Text("完成", fontSize = 13.sp)
            }
        }
    }
}

/** 批量选择勾选圈：选中粉红实心 + 白勾，未选空心圈。 */
@Composable
private fun SelectionCheck(checked: Boolean) {
    Box(
        modifier = Modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(
                if (checked) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.18f),
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) {
            Icon(
                Icons.Filled.Check,
                contentDescription = "已选中",
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun MessageSearchPill(
    query: String,
    onQueryChange: (String) -> Unit,
    backdrop: Backdrop,
    darkTheme: Boolean,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(backdrop, darkTheme, shape = CircleShape, blurRadius = 10.dp, lensDepth = 12.dp),
    ) {
        TextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = { Text("搜索留言或昵称...", fontSize = 14.sp) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                AnimatedVisibility(
                    visible = query.isNotEmpty(),
                    enter = fadeIn(tween(180)) + scaleIn(spring(dampingRatio = 0.6f, stiffness = 500f), initialScale = 0.6f),
                    exit = fadeOut(tween(130)) + scaleOut(tween(150), targetScale = 0.6f),
                    label = "search_clear",
                ) {
                    BounceIconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Filled.Close, contentDescription = "清空搜索")
                    }
                }
            },
            singleLine = true,
            colors = glassFieldColors(),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun EmptyGlassBox(
    text: String,
    backdrop: Backdrop,
    darkTheme: Boolean,
    icon: ImageVector? = null,
    subtitle: String? = null,
) {
    StaggerEntrance(0) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = AdminSpacing.CardGap)
            .liquidGlass(backdrop, darkTheme, shape = AdminCardShape)
            .padding(horizontal = 24.dp, vertical = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        EmptyStateView(title = text, subtitle = subtitle, icon = icon)
    }
    }
}

/** 加载状态：与空状态分开，首次加载不再误报「还没有」。 */
@Composable
private fun LoadingGlassBox(text: String, backdrop: Backdrop, darkTheme: Boolean) {
    StaggerEntrance(0) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = AdminSpacing.CardGap)
            .liquidGlass(backdrop, darkTheme, shape = AdminCardShape)
            .padding(horizontal = 24.dp, vertical = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(12.dp))
                Text(text = text, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            SkeletonRows(rows = 3, modifier = Modifier.fillMaxWidth())
        }
    }
    }
}

@Composable
private fun MessageGlassCard(
    message: GuestMessage,
    selected: Boolean,
    compactPreview: Boolean,
    backdrop: Backdrop,
    darkTheme: Boolean,
    selectionMode: Boolean = false,
    checked: Boolean = false,
    onClick: (() -> Unit)?,
    onDeleteClick: () -> Unit,
) {
    val cardShape = AdminCardShape
    val selectedTint = if (selected) MaterialTheme.colorScheme.primary else null
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(
                backdrop = backdrop,
                darkTheme = darkTheme,
                shape = cardShape,
                blurRadius = 12.dp,
                lensDepth = 14.dp,
                surfaceAlpha = if (selected) 0.28f else if (darkTheme) 0.16f else 0.24f,
                tintColor = selectedTint,
            )
            .clip(cardShape)
            .then(if (onClick != null) Modifier.bouncyClickable(pressedScale = 0.98f, tilt = true, onClick = onClick) else Modifier)
            .padding(horizontal = AdminSpacing.CompactCardPaddingHorizontal, vertical = AdminSpacing.CompactCardPaddingVertical),
        verticalAlignment = Alignment.Top,
    ) {
        if (selectionMode) {
            SelectionCheck(checked = checked)
            Spacer(Modifier.width(10.dp))
        }
        val initial = message.displayName.firstOrNull()?.uppercaseChar()?.toString() ?: "?"
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = initial,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
        }

        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = message.displayName,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = message.formattedTime,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                // 超长留言只显示前 1000 字，防排版拖垮列表（原文删除/导出不受影响）
                text = if (message.text.length > 1000) {
                    message.text.take(1000) + "…"
                } else {
                    message.text
                },
                fontSize = 15.sp,
                lineHeight = 22.sp,
                maxLines = if (compactPreview) 2 else Int.MAX_VALUE,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (!compactPreview && !selectionMode) {
            BounceIconButton(
                onClick = onDeleteClick,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.error.copy(alpha = 0.10f)),
            ) {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = "删除留言",
                    tint = MaterialTheme.colorScheme.error.copy(alpha = 0.82f),
                )
            }
        }
    }
}

@Composable
private fun MessageDetailGlassPanel(
    message: GuestMessage?,
    backdrop: Backdrop,
    darkTheme: Boolean,
    onCopy: (String) -> Unit,
    onDeleteClick: (GuestMessage) -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(spring(dampingRatio = 0.85f, stiffness = 380f))
            .liquidGlass(backdrop, darkTheme, shape = AdminLargeCardShape, blurRadius = 12.dp, lensDepth = 16.dp)
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        AnimatedContent(
            targetState = message,
            transitionSpec = {
                (fadeIn(tween(260)) + scaleIn(tween(300), initialScale = 0.98f))
                    .togetherWith(fadeOut(tween(160)))
            },
            label = "message_detail_switch",
        ) { current ->
        Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        if (current == null) {
            Text("选一条留言，在这里看完整内容", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 15.sp)
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val initial = current.displayName.firstOrNull()?.uppercaseChar()?.toString() ?: "?"
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.26f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(initial, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(current.displayName, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Text("ID #${current.id} · ${current.formattedTime}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Text(
                text = if (current.text.length > 5000) {
                    current.text.take(5000) + "…（过长已截断显示）"
                } else {
                    current.text
                },
                fontSize = 18.sp,
                lineHeight = 28.sp,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                InnerTonalPillButton(
                    text = "删除留言",
                    leadingIcon = Icons.Filled.DeleteOutline,
                    containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.18f),
                    contentColor = MaterialTheme.colorScheme.error,
                    onClick = { onDeleteClick(current) },
                )
                InnerTonalPillButton(
                    text = "复制正文",
                    leadingIcon = Icons.Filled.ContentCopy,
                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.20f),
                    contentColor = MaterialTheme.colorScheme.primary,
                    onClick = {
                        clipboard.setText(AnnotatedString(current.text))
                        onCopy(current.text)
                    },
                )
            }
        }
        }
        }
    }
}

@Composable
private fun SiteOverviewGlassCard(
    totalMessages: Int,
    todayMessages: Int,
    announcement: String,
    announcementKnown: Boolean = true,
    announcementError: String? = null,
    backdrop: Backdrop,
    darkTheme: Boolean,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(spring(dampingRatio = 0.85f, stiffness = 380f))
            .liquidGlass(backdrop, darkTheme, shape = AdminCardShape, blurRadius = 12.dp, lensDepth = 16.dp)
            .padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            OverviewStatColumn("总留言数", totalMessages, Modifier.weight(1f))
            OverviewStatColumn("今日新增", todayMessages, Modifier.weight(1f), prefix = "+")
            OverviewStatColumn(
                "公告状态",
                when {
                    announcement.isNotBlank() -> "展示中"
                    announcementKnown -> "已撤下"
                    announcementError != null -> "读取失败"
                    else -> "读取中"
                },
                Modifier.weight(1f),
            )
        }
        Text(
            text = when {
                announcement.isNotBlank() -> "当前公告：$announcement"
                announcementKnown -> "当前首页未展示公告横幅"
                announcementError != null -> "公告读取失败：$announcementError（下拉刷新重试）"
                else -> "正在读取公告…"
            },
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun OverviewStatColumn(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontSize = 24.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun OverviewStatColumn(
    label: String,
    value: Int,
    modifier: Modifier = Modifier,
    prefix: String = "",
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (prefix.isNotEmpty()) {
                Text(prefix, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            }
            RollingNumberText(
                value = value,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
fun AnnouncementScreen(
    currentAnnouncement: String,
    announcementKnown: Boolean = true,
    announcementError: String? = null,
    busy: Boolean,
    tier: WindowTier,
    backdrop: Backdrop,
    darkTheme: Boolean,
    onRefresh: () -> Unit,
    // 发布结果回调：成功才同步草稿基线，失败保留草稿不丢（见发布按钮）
    onPublish: (String, (Boolean) -> Unit) -> Unit,
    scheduledText: String = "",
    scheduledAtMillis: Long = 0L,
    onSchedule: (String, Long) -> Unit = { _, _ -> },
    onCancelSchedule: () -> Unit = {},
) {
    // 草稿横竖屏不丢；lastSynced 是草稿的基线（上次与线上一致时的内容），
    // 用来判断草稿有没有未发布修改，刷新时不静默覆盖（见下面 LaunchedEffect）
    var draft by rememberSaveable { mutableStateOf(currentAnnouncement) }
    var lastSynced by rememberSaveable { mutableStateOf(currentAnnouncement) }
    // 线上内容变了但草稿有未发布修改时，先挂起等用户决定载入还是保留
    var pendingOnline by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingSyncConfirm by remember { mutableStateOf(false) }
    // 定时内容单独编辑：已设定时就载入已设内容，只改时间点「更新定时」
    // 不会拿上方公告草稿覆盖它。还没设定时且没动过这个框时，
    // 设置定时用上方编辑内容（与旧行为一致）；动过就以这个框为准（留空=定时撤下）。
    var scheduledDraft by rememberSaveable(scheduledText, scheduledAtMillis) {
        mutableStateOf(if (scheduledAtMillis > 0L) scheduledText else "")
    }
    var scheduledDraftTouched by rememberSaveable(scheduledText, scheduledAtMillis) {
        mutableStateOf(false)
    }
    // 定时发布选中的时间（本地定时，存本机）
    var selectedAt by rememberSaveable(scheduledAtMillis) { mutableStateOf(scheduledAtMillis) }

    LaunchedEffect(currentAnnouncement) {
        when {
            currentAnnouncement == lastSynced -> Unit
            // 草稿没改过：线上新内容直接载入
            draft == lastSynced -> {
                draft = currentAnnouncement
                lastSynced = currentAnnouncement
                pendingOnline = null
            }
            // 草稿有未发布修改：不覆盖，挂起提示（下方横幅二选一）
            else -> pendingOnline = currentAnnouncement
        }
    }
    val context = LocalContext.current
    val remaining = AdminDataParser.MAX_ANNOUNCEMENT_LENGTH - draft.length

    val editorSection: @Composable (Modifier) -> Unit = { mod ->
        Column(modifier = mod, verticalArrangement = Arrangement.spacedBy(AdminSpacing.CardGap)) {
            StaggerEntrance(0) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                SectionTitle("首页公告横幅")
                BounceTextButton(
                    onClick = {
                        if (draft != lastSynced) pendingSyncConfirm = true else onRefresh()
                    },
                    enabled = !busy,
                ) { Text("同步线上内容") }
            }
            }

            if (!announcementKnown) {
                Text(
                    text = if (announcementError != null) {
                        "线上公告读取失败：$announcementError。编辑框里的内容不代表线上现状，同步成功前别据此判断已撤下。"
                    } else {
                        "正在读取线上公告，编辑框内容还不代表线上现状。"
                    },
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            pendingOnline?.let { online ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlass(backdrop, darkTheme, shape = AdminCardShape)
                        .padding(AdminSpacing.InnerCardPadding),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        "线上公告已更新，但编辑框里有未发布的修改，未自动覆盖。",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Text(
                        "线上内容：「${online.take(120)}${if (online.length > 120) "…" else ""}」",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BounceTextButton(onClick = {
                            draft = online
                            lastSynced = online
                            pendingOnline = null
                        }) { Text("载入线上内容", fontSize = 13.sp) }
                        BounceTextButton(onClick = {
                            // 保留草稿，基线推进到线上内容，之后刷新不再重复提示这一版
                            lastSynced = online
                            pendingOnline = null
                        }) { Text("保留我的草稿", fontSize = 13.sp) }
                    }
                }
            }

            StaggerEntrance(1) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(spring(dampingRatio = 0.85f, stiffness = 380f))
                    .liquidGlass(backdrop, darkTheme, shape = AdminCardShape)
                    .padding(AdminSpacing.InnerCardPadding),
            ) {
                TextField(
                    value = draft,
                    onValueChange = { next ->
                        if (next.length <= AdminDataParser.MAX_ANNOUNCEMENT_LENGTH ||
                            next.length < draft.length
                        ) {
                            draft = next
                        }
                    },
                    placeholder = { Text("输入公告内容") },
                    minLines = 5,
                    maxLines = 8,
                    colors = glassFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = if (remaining < 0) {
                        "${draft.length} / ${AdminDataParser.MAX_ANNOUNCEMENT_LENGTH}（超出 ${-remaining} 字）"
                    } else {
                        "${draft.length} / ${AdminDataParser.MAX_ANNOUNCEMENT_LENGTH}"
                    },
                    fontSize = 12.sp,
                    color = if (remaining < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .align(Alignment.End)
                        .padding(end = 8.dp, bottom = 4.dp),
                )
            }
            }

            var pendingUnpublish by remember { mutableStateOf(false) }
            if (pendingUnpublish) {
                AnimatedAlertDialog(
                    title = "撤下当前公告？",
                    text = "撤下后首页将不再显示公告横幅。",
                    confirmText = "撤下",
                    confirmColor = MaterialTheme.colorScheme.error,
                    onConfirm = {
                        pendingUnpublish = false
                        onPublish("") { success ->
                            if (success) {
                                draft = ""
                                lastSynced = ""
                                pendingOnline = null
                            }
                        }
                    },
                    onDismiss = { pendingUnpublish = false },
                )
            }

            StaggerEntrance(2) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                LiquidGlassButton(
                    onClick = {
                        val publishing = draft
                        onPublish(publishing) { success ->
                            if (success) {
                                lastSynced = publishing
                                pendingOnline = null
                            }
                        }
                    },
                    enabled = !busy && remaining >= 0,
                    backdrop = backdrop,
                    darkTheme = darkTheme,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                ) {
                    if (busy) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.primary)
                    } else {
                        Text("发布", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                    }
                }

                LiquidGlassButton(
                    onClick = { pendingUnpublish = true },
                    enabled = !busy,
                    backdrop = backdrop,
                    darkTheme = darkTheme,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.height(48.dp),
                ) {
                    Text("撤下", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
                }
            }
            }

            StaggerEntrance(3) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(spring(dampingRatio = 0.85f, stiffness = 380f))
                    .liquidGlass(backdrop, darkTheme, shape = AdminCardShape)
                    .padding(AdminSpacing.CardPadding),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("定时发布", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
                Text(
                    "到时间自动把下面「定时内容」发成公告（留空则定时撤下）。" +
                        "已设定时内容会载入下面的框，只改时间不会覆盖内容。" +
                        "服务端定时：App 关闭也会到点发布，可在三端查看/取消。",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (scheduledAtMillis > 0L) {
                    Text(
                        "已设定：" + SimpleDateFormat("MM-dd HH:mm", Locale.CHINA)
                            .format(Date(scheduledAtMillis)) +
                            if (scheduledText.isBlank()) " 撤下公告" else " 发布「$scheduledText」",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Text("定时内容", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(AdminInnerShape)
                        .background(
                            if (darkTheme) Color.White.copy(alpha = 0.08f)
                            else Color(0xFF0E1726).copy(alpha = 0.06f),
                        ),
                ) {
                    TextField(
                        value = scheduledDraft,
                        onValueChange = { next ->
                            // 同公告框：超长时变短永远放行，删得掉字
                            if (next.length <= AdminDataParser.MAX_ANNOUNCEMENT_LENGTH ||
                                next.length < scheduledDraft.length
                            ) {
                                scheduledDraft = next
                                scheduledDraftTouched = true
                            }
                        },
                        placeholder = {
                            Text(
                                if (scheduledAtMillis > 0L) {
                                    "定时发布的内容（留空=定时撤下）"
                                } else {
                                    "没填过时用上方编辑内容；填了以这里为准（留空=定时撤下）"
                                },
                                fontSize = 13.sp,
                            )
                        },
                        minLines = 2,
                        maxLines = 4,
                        colors = glassFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BounceTextButton(onClick = {
                        scheduledDraft = draft
                        scheduledDraftTouched = true
                    }) { Text("载入上方编辑内容", fontSize = 13.sp) }
                    Spacer(Modifier.weight(1f))
                    Text(
                        "${scheduledDraft.length} / ${AdminDataParser.MAX_ANNOUNCEMENT_LENGTH}",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    InnerTonalPillButton(
                        text = "10 分钟后",
                        onClick = { selectedAt = System.currentTimeMillis() + 10 * 60 * 1000L },
                        modifier = Modifier.weight(1f),
                    )
                    InnerTonalPillButton(
                        text = "1 小时后",
                        onClick = { selectedAt = System.currentTimeMillis() + 60 * 60 * 1000L },
                        modifier = Modifier.weight(1f),
                    )
                    InnerTonalPillButton(
                        text = "明天 9 点",
                        onClick = {
                            val cal = Calendar.getInstance()
                            cal.add(Calendar.DAY_OF_YEAR, 1)
                            cal.set(Calendar.HOUR_OF_DAY, 9)
                            cal.set(Calendar.MINUTE, 0)
                            cal.set(Calendar.SECOND, 0)
                            selectedAt = cal.timeInMillis
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BounceTextButton(onClick = {
                        val now = Calendar.getInstance()
                        android.app.DatePickerDialog(
                            context,
                            { _, year, month, day ->
                                android.app.TimePickerDialog(
                                    context,
                                    { _, hour, minute ->
                                        val cal = Calendar.getInstance()
                                        cal.set(year, month, day, hour, minute, 0)
                                        cal.set(Calendar.MILLISECOND, 0)
                                        selectedAt = cal.timeInMillis
                                    },
                                    now.get(Calendar.HOUR_OF_DAY),
                                    now.get(Calendar.MINUTE),
                                    true,
                                ).show()
                            },
                            now.get(Calendar.YEAR),
                            now.get(Calendar.MONTH),
                            now.get(Calendar.DAY_OF_MONTH),
                        ).show()
                    }) { Text("自选时间", fontSize = 13.sp) }
                    Text(
                        text = if (selectedAt > 0L) {
                            "将发布于 " + SimpleDateFormat("MM-dd HH:mm", Locale.CHINA)
                                .format(Date(selectedAt))
                        } else {
                            "还没选时间"
                        },
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    InnerTonalPillButton(
                        text = if (scheduledAtMillis > 0L) "更新定时" else "设置定时发布",
                        enabled = !busy && selectedAt > System.currentTimeMillis(),
                        onClick = {
                            // 已有定时或动过定时内容框：以定时内容为准，
                            // 只改时间不会被上方草稿覆盖；全新定时且没动过框
                            // 才用上方编辑内容（旧行为）
                            val content = if (scheduledAtMillis > 0L || scheduledDraftTouched) {
                                scheduledDraft
                            } else {
                                draft
                            }
                            onSchedule(content, selectedAt)
                        },
                        modifier = Modifier.weight(1f),
                    )
                    if (scheduledAtMillis > 0L) {
                        BounceTextButton(
                            onClick = {
                                scheduledDraft = ""
                                scheduledDraftTouched = false
                                onCancelSchedule()
                            },
                            enabled = !busy,
                        ) {
                            Text("取消定时", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
            }
        }
    }

    val previewSection: @Composable (Modifier) -> Unit = { mod ->
        Column(modifier = mod, verticalArrangement = Arrangement.spacedBy(AdminSpacing.CardGap)) {
            StaggerEntrance(0) {
                SectionTitle("首页横幅实时预览")
            }
            StaggerEntrance(1) {
            BannerPreviewCard(
                title = "深色主题效果",
                content = draft,
                previewDark = true,
                backdrop = backdrop,
                darkTheme = darkTheme,
            )
            }
            StaggerEntrance(2) {
            BannerPreviewCard(
                title = "浅色主题效果",
                content = draft,
                previewDark = false,
                backdrop = backdrop,
                darkTheme = darkTheme,
            )
            }
        }
    }

    if (tier == WindowTier.EXPANDED) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            editorSection(
                Modifier
                    .weight(0.52f)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 28.dp),
            )
            previewSection(
                Modifier
                    .weight(0.48f)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 28.dp),
            )
        }
    } else {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                modifier = Modifier
                    .widthIn(max = if (tier == WindowTier.MEDIUM) 680.dp else 1000.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 112.dp),
                verticalArrangement = Arrangement.spacedBy(AdminSpacing.SectionGap),
            ) {
                StaggerEntrance(0) {
                BannerPreviewCard(
                    title = "当前线上预览",
                    content = draft,
                    previewDark = darkTheme,
                    backdrop = backdrop,
                    darkTheme = darkTheme,
                )
                }
                editorSection(Modifier.fillMaxWidth())
            }
        }
    }

    if (pendingSyncConfirm) {
        AnimatedAlertDialog(
            title = "同步线上内容？",
            text = "编辑框里有未发布的修改，同步会用线上公告覆盖它，修改将丢失。",
            confirmText = "覆盖并同步",
            confirmColor = MaterialTheme.colorScheme.error,
            onConfirm = {
                pendingSyncConfirm = false
                // 先对齐基线，刷新回来的新内容才能自动载入（见 LaunchedEffect）
                draft = currentAnnouncement
                lastSynced = currentAnnouncement
                pendingOnline = null
                onRefresh()
            },
            onDismiss = { pendingSyncConfirm = false },
        )
    }
}

@Composable
private fun BannerPreviewCard(
    title: String,
    content: String,
    previewDark: Boolean,
    backdrop: Backdrop,
    darkTheme: Boolean,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(spring(dampingRatio = 0.85f, stiffness = 380f))
            .liquidGlass(backdrop, darkTheme, shape = AdminCardShape)
            .padding(AdminSpacing.CardPadding),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(title, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(AdminInnerShape)
                .background(if (previewDark) Color(0xFF0E1728) else Color(0xFFEAF2F8))
                .padding(horizontal = AdminSpacing.CompactCardPaddingHorizontal, vertical = AdminSpacing.CompactCardPaddingVertical),
        ) {
            Text(
                text = content.trim().ifEmpty { "（公告已撤下，首页不显示横幅）" },
                fontSize = 14.sp,
                color = if (content.isBlank()) {
                    if (previewDark) Color(0xFF8A99B0) else Color(0xFF52657C)
                } else {
                    if (previewDark) Color.White else Color(0xFF0F172A)
                },
            )
        }
    }
}


/** 四宫格入口卡：圆角玻璃 + 粉红图标 + 标题/副标，按压回弹。 */
@Composable
private fun ModuleGridCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    badge: String,
    backdrop: Backdrop,
    darkTheme: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier = modifier
            .liquidGlass(backdrop, darkTheme, shape = AdminCardShape)
            .bouncyClickable(pressedScale = 0.96f, tilt = true) { onClick() }
            .padding(AdminSpacing.CardPadding),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp),
            )
        }
        Text(label, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Text(
            badge,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun SettingsScreen(
    email: String,
    messageCount: Int,
    sitePageVersion: String,
    messageTotal: Int?,
    driveUsedBytes: Long,
    accounts: List<SiteAccount>,
    usersLoading: Boolean = false,
    usersError: String? = null,
    busyPermissionKey: String? = null,
    onRefreshUsers: () -> Unit = {},
    onSetPermission: (SiteAccount, String, Boolean) -> Unit = { _, _, _ -> },
    onRequireReverify: (SiteAccount) -> Unit = {},
    deletingAccount: String? = null,
    onDeleteUser: (SiteAccount) -> Unit = {},
    driveFiles: List<DriveFile> = emptyList(),
    hasAnnouncement: Boolean?,
    announcementError: String? = null,
    siteStatusError: String? = null,
    gateError: String? = null,
    themeMode: ThemeMode,
    tier: WindowTier,
    backdrop: Backdrop,
    darkTheme: Boolean,
    onSelectTheme: (ThemeMode) -> Unit,
    onJumpTab: (AdminTab) -> Unit,
    onRefreshAll: () -> Unit,
    siteUserName: String = "",
    siteUserPassword: String = "",
    onSaveSiteUser: (String, String) -> Unit = { _, _ -> },
    gateEnabled: Boolean? = null,
    gateBusy: Boolean = false,
    onToggleGate: (Boolean) -> Unit = {},
    biometricEnabled: Boolean = false,
    onToggleBiometric: (Boolean) -> Unit = {},
    notifyEnabled: Boolean = false,
    onToggleNotify: (Boolean) -> Unit = {},
    operationLogs: List<OperationLogEntry> = emptyList(),
    serverAudit: List<ServerAuditEntry>? = null,
    serverAuditError: String? = null,
    onClearOperationLog: () -> Unit = {},
    onExportMessages: () -> Unit = {},
    onExportUsers: () -> Unit = {},
    onExportOperationLog: () -> Unit = {},
    onOpenWebPreview: () -> Unit,
    onLogout: () -> Unit,
) {
    val deckAndTheme: @Composable (Modifier) -> Unit = { mod ->
        Column(modifier = mod, verticalArrangement = Arrangement.spacedBy(AdminSpacing.SectionGap)) {
            StaggerEntrance(0) {
            // 四宫格入口（界面优化方向：深灰底、粉红点缀、圆角卡片）
            Column(verticalArrangement = Arrangement.spacedBy(AdminSpacing.CardGap)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AdminSpacing.CardGap),
                ) {
                    ModuleGridCard(
                        icon = Icons.Filled.ChatBubble,
                        label = "留言",
                        badge = "$messageCount 条",
                        backdrop = backdrop,
                        darkTheme = darkTheme,
                        modifier = Modifier.weight(1f),
                        onClick = { onJumpTab(AdminTab.MESSAGES) },
                    )
                    ModuleGridCard(
                        icon = Icons.Filled.Campaign,
                        label = "公告",
                        badge = when (hasAnnouncement) {
                            true -> "展示中"
                            false -> "已撤下"
                            null -> if (announcementError != null) "读取失败" else "读取中"
                        },
                        backdrop = backdrop,
                        darkTheme = darkTheme,
                        modifier = Modifier.weight(1f),
                        onClick = { onJumpTab(AdminTab.ANNOUNCEMENT) },
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AdminSpacing.CardGap),
                ) {
                    ModuleGridCard(
                        icon = Icons.Filled.Cloud,
                        label = "网盘",
                        badge = "文件 · 权限在全部用户",
                        backdrop = backdrop,
                        darkTheme = darkTheme,
                        modifier = Modifier.weight(1f),
                        onClick = { onJumpTab(AdminTab.DRIVE) },
                    )
                    ModuleGridCard(
                        icon = Icons.Filled.Public,
                        label = "在线预览",
                        badge = "kotiya.kz.ci",
                        backdrop = backdrop,
                        darkTheme = darkTheme,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenWebPreview,
                    )
                }
            }
            }

            StaggerEntrance(1) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(backdrop, darkTheme, shape = AdminCardShape)
                    .padding(AdminSpacing.CardPadding),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CardTitle("外观主题")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ThemeMode.entries.forEach { mode ->
                        val selected = themeMode == mode
                        val optionBg by animateColorAsState(
                            targetValue = if (selected) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
                            } else {
                                Color.Transparent
                            },
                            animationSpec = tween(280),
                            label = "theme_option_bg",
                        )
                        val optionColor by animateColorAsState(
                            targetValue = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            animationSpec = tween(280),
                            label = "theme_option_color",
                        )
                        val optionScale by animateFloatAsState(
                            targetValue = if (selected) 1.05f else 1f,
                            animationSpec = spring(dampingRatio = 0.6f, stiffness = 500f),
                            label = "theme_option_scale",
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(CircleShape)
                                .background(optionBg)
                                .bouncyClickable(pressedScale = 0.92f) { onSelectTheme(mode) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = mode.label,
                                fontSize = 13.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = optionColor,
                                modifier = Modifier.graphicsLayer {
                                    scaleX = optionScale
                                    scaleY = optionScale
                                },
                            )
                        }
                    }
                }
            }
            }

            StaggerEntrance(2) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(backdrop, darkTheme, shape = AdminCardShape)
                    .padding(AdminSpacing.CardPadding),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                CardTitle("安全与通知")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Filled.Fingerprint,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("指纹锁", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            "打开后台先验证指纹/锁屏密码，默认关",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = biometricEnabled,
                        onCheckedChange = onToggleBiometric,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Filled.Notifications,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("新留言通知", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            "打开时检查，前台每 5 分钟轮询；开启时申请通知权限",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = notifyEnabled,
                        onCheckedChange = onToggleNotify,
                    )
                }
            }
            }
        }
    }

    val infoAndLogout: @Composable (Modifier) -> Unit = { mod ->
        Column(modifier = mod, verticalArrangement = Arrangement.spacedBy(AdminSpacing.SectionGap)) {
            StaggerEntrance(0) {
            SiteStatusCard(
                sitePageVersion = sitePageVersion,
                messageTotal = messageTotal,
                loadError = siteStatusError,
                driveUsedBytes = driveUsedBytes,
                backdrop = backdrop,
                darkTheme = darkTheme,
            )
            }

            StaggerEntrance(1) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(spring(dampingRatio = 0.85f, stiffness = 380f))
                    .liquidGlass(backdrop, darkTheme, shape = AdminCardShape)
                    .padding(AdminSpacing.CardPadding),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CardTitle("开屏视频")
                Text(
                    "关闭后，所有访客打开网站都不再被要求看开屏视频。已看过的账号记录会保留，" +
                        "重新启用后看过的人仍不用再看。设置里手动「重看开屏」不受这个开关影响。",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = when (gateEnabled) {
                        null -> if (gateError != null) "读取失败" else "读取中…"
                        true -> "已启用"
                        false -> "已关闭"
                    },
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (gateEnabled == true) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                var pendingGateNext by remember { mutableStateOf<Boolean?>(null) }
                pendingGateNext?.let { next ->
                    AnimatedAlertDialog(
                        title = if (next) "启用开屏视频？" else "关闭开屏视频？",
                        text = if (next) "访客刷新首页后会看到开屏视频。" else "访客刷新首页后将直接进入主页。",
                        confirmText = if (next) "启用" else "关闭",
                        confirmColor = if (next) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        onConfirm = {
                            pendingGateNext = null
                            onToggleGate(next)
                        },
                        onDismiss = { pendingGateNext = null },
                    )
                }
                InnerTonalPillButton(
                    text = when (gateEnabled) {
                        null -> if (gateError != null) "下拉重试" else "读取中…"
                        true -> "关闭开屏视频"
                        false -> "启用开屏视频"
                    },
                    enabled = gateEnabled != null,
                    busy = gateBusy,
                    onClick = { gateEnabled?.let { pendingGateNext = !it } },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            }

            StaggerEntrance(2) {
            AllUsersCard(
                accounts = accounts,
                driveFiles = driveFiles,
                loading = usersLoading,
                error = usersError,
                busyPermissionKey = busyPermissionKey,
                backdrop = backdrop,
                darkTheme = darkTheme,
                onRefresh = onRefreshUsers,
                onSetPermission = onSetPermission,
                onRequireReverify = onRequireReverify,
                deletingAccount = deletingAccount,
                onDeleteUser = onDeleteUser,
            )
            }

            StaggerEntrance(3) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(backdrop, darkTheme, shape = AdminCardShape)
                    .padding(AdminSpacing.CardPadding),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CardTitle("站点与版本")
                Text("站点：kotiya.kz.ci", fontSize = 14.sp)
                Text("当前账号：${email.ifBlank { "未知" }}", fontSize = 14.sp)
                Text(
                    "版本：v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · 平板自适应 + 液态玻璃",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "开源致谢：GPL-2.0 · Kyant0 Backdrop · Uiverse.io codebykay101 (MIT)",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            }

            StaggerEntrance(4) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(backdrop, darkTheme, shape = AdminCardShape)
                    .clip(AdminCardShape)
                    .bouncyClickable(pressedScale = 0.98f, tilt = true) { onOpenWebPreview() }
                    .padding(AdminSpacing.CardPadding),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("在线预览", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                    Text(
                        "kotiya.kz.ci",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                InnerTonalPillButton(
                    text = "打开",
                    onClick = onOpenWebPreview,
                    leadingIcon = Icons.Filled.Public,
                )
            }
            }

            StaggerEntrance(5) {
            // 账号名横竖屏不丢；密码不进 savedInstanceState（明文不落 Bundle），
            // 旋转后需重输——已保存的密码仍在上层，重新进入会重新载入
            var draftName by rememberSaveable(siteUserName) { mutableStateOf(siteUserName) }
            var draftPassword by remember(siteUserPassword) { mutableStateOf(siteUserPassword) }
            var showSitePassword by rememberSaveable { mutableStateOf(false) }
            val fieldBg = if (darkTheme) Color.White.copy(alpha = 0.08f)
                else Color(0xFF0E1726).copy(alpha = 0.06f)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(backdrop, darkTheme, shape = AdminCardShape)
                    .padding(AdminSpacing.CardPadding),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CardTitle("预览账号")
                Text(
                    "打开预览时自动登录此普通账号。",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(AdminInnerShape)
                        .background(fieldBg),
                ) {
                    TextField(
                        value = draftName,
                        onValueChange = { draftName = it },
                        placeholder = { Text("普通账号名") },
                        singleLine = true,
                        colors = glassFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(AdminInnerShape)
                        .background(fieldBg),
                ) {
                    TextField(
                        value = draftPassword,
                        onValueChange = { draftPassword = it },
                        placeholder = { Text("普通账号密码") },
                        singleLine = true,
                        visualTransformation = if (showSitePassword) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            BounceIconButton(onClick = { showSitePassword = !showSitePassword }) {
                                Icon(
                                    imageVector = if (showSitePassword) {
                                        Icons.Filled.VisibilityOff
                                    } else {
                                        Icons.Filled.Visibility
                                    },
                                    contentDescription = if (showSitePassword) "隐藏密码" else "显示密码",
                                )
                            }
                        },
                        colors = glassFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    InnerTonalPillButton(
                        text = "保存",
                        enabled = draftName.isBlank() || draftPassword.isNotEmpty(),
                        onClick = {
                            if (draftName.isBlank()) {
                                draftPassword = ""
                                onSaveSiteUser("", "")
                            } else {
                                onSaveSiteUser(draftName.trim(), draftPassword)
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                    if (siteUserName.isNotBlank()) {
                        BounceTextButton(onClick = {
                            draftName = ""
                            draftPassword = ""
                            onSaveSiteUser("", "")
                        }) { Text("清除") }
                    }
                }
            }
            }

            StaggerEntrance(6) {
            ExportCard(
                messageCount = messageCount,
                userCount = accounts.size,
                logCount = operationLogs.size,
                backdrop = backdrop,
                darkTheme = darkTheme,
                onExportMessages = onExportMessages,
                onExportUsers = onExportUsers,
                onExportOperationLog = onExportOperationLog,
            )
            }

            StaggerEntrance(7) {
            OperationLogCard(
                entries = operationLogs,
                backdrop = backdrop,
                darkTheme = darkTheme,
                onClear = onClearOperationLog,
            )
            }

            StaggerEntrance(8) {
            ServerAuditCard(
                entries = serverAudit,
                error = serverAuditError,
                backdrop = backdrop,
                darkTheme = darkTheme,
            )
            }

            StaggerEntrance(9) {
            PrivacyCard(backdrop = backdrop, darkTheme = darkTheme)
            }

            var pendingLogout by remember { mutableStateOf(false) }
            if (pendingLogout) {
                AnimatedAlertDialog(
                    title = "退出登录？",
                    text = "退出后需要重新输入管理员账号和密码。",
                    confirmText = "退出",
                    confirmColor = MaterialTheme.colorScheme.error,
                    onConfirm = {
                        pendingLogout = false
                        onLogout()
                    },
                    onDismiss = { pendingLogout = false },
                )
            }

            StaggerEntrance(10) {
            LiquidGlassButton(
                onClick = { pendingLogout = true },
                backdrop = backdrop,
                darkTheme = darkTheme,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                Text("退出登录", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
            }
            }
        }
    }

    if (tier == WindowTier.EXPANDED) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            deckAndTheme(
                Modifier
                    .weight(0.50f)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 28.dp),
            )
            // 下拉刷新包在滚动容器外层（右栏含全部用户卡）
            PullRefreshContainer(
                isRefreshing = usersLoading,
                onRefresh = onRefreshUsers,
                modifier = Modifier.weight(0.50f).fillMaxHeight(),
            ) {
                infoAndLogout(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 28.dp),
                )
            }
        }
    } else {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            PullRefreshContainer(
                isRefreshing = usersLoading,
                onRefresh = onRefreshUsers,
                modifier = Modifier
                    .fillMaxHeight()
                    .widthIn(max = if (tier == WindowTier.MEDIUM) 680.dp else 1000.dp)
                    .fillMaxWidth(),
            ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 112.dp),
                verticalArrangement = Arrangement.spacedBy(AdminSpacing.SectionGap),
            ) {
                deckAndTheme(Modifier.fillMaxWidth())
                infoAndLogout(Modifier.fillMaxWidth())
            }
            }
        }
    }
}

/**
 * 全部用户（同步网页后台 .145）：注册名单走 admin_list_users，
 * 点开用户开关网盘进入/网盘上传/学习区权限（邀请码已取消），
 * 并可要求再次验证学习图案；头像与学习同步包在详情里一并看。
 */
@Composable
private fun AllUsersCard(
    accounts: List<SiteAccount>,
    driveFiles: List<DriveFile>,
    loading: Boolean,
    error: String?,
    busyPermissionKey: String?,
    backdrop: Backdrop,
    darkTheme: Boolean,
    onRefresh: () -> Unit,
    onSetPermission: (SiteAccount, String, Boolean) -> Unit,
    onRequireReverify: (SiteAccount) -> Unit,
    deletingAccount: String? = null,
    onDeleteUser: (SiteAccount) -> Unit = {},
) {
    // 删除用户二次确认：待删用户（确认弹窗确认后才调 onDeleteUser）
    var pendingDeleteUser by remember { mutableStateOf<SiteAccount?>(null) }
    // 搜索/展开用户横竖屏不丢；列表在设置页纵向滚动容器内没法嵌 LazyColumn，
    // 改为限量渲染 + 展开更多，避免几百用户一次性全部组合
    var query by rememberSaveable(key = "users_query") { mutableStateOf("") }
    var expandedKey by rememberSaveable(key = "users_expanded") { mutableStateOf<String?>(null) }
    var visibleCount by rememberSaveable(key = "users_visible") { mutableStateOf(30) }
    val filtered = remember(accounts, query) { AdminDataParser.filterAccounts(accounts, query) }
    val registeredCount = remember(accounts) { accounts.count { it.isRegistered } }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(spring(dampingRatio = 0.85f, stiffness = 380f))
            .liquidGlass(backdrop, darkTheme, shape = AdminCardShape)
            .padding(AdminSpacing.CardPadding),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Filled.People,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                CardTitle("全部用户")
            }
            BounceTextButton(onClick = onRefresh, enabled = !loading) {
                Text(if (loading) "刷新中…" else "刷新列表")
            }
        }
        Text(
            "全部注册用户都在这。点开某个用户就能设置他的权限：网盘进入、网盘上传、学习区" +
                "（邀请码已取消，不用再发码）。开关即时保存到服务端。只有管理员能读能改，" +
                "密码加密保存、这里看不到。",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CircleShape)
                .background(
                    if (darkTheme) Color.White.copy(alpha = 0.08f)
                    else Color(0xFF0E1726).copy(alpha = 0.06f),
                ),
        ) {
            TextField(
                value = query,
                onValueChange = {
                    query = it
                    visibleCount = 30
                },
                placeholder = { Text("搜索账号名", fontSize = 14.sp) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        BounceIconButton(onClick = {
                            query = ""
                            visibleCount = 30
                        }) {
                            Icon(Icons.Filled.Close, contentDescription = "清空搜索")
                        }
                    }
                },
                singleLine = true,
                colors = glassFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (!loading && error == null && query.isBlank() && registeredCount > 0) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("共 ", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                RollingNumberText(
                    value = registeredCount,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    " 个注册用户 · 点用户设置权限",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            Text(
                text = when {
                    loading && accounts.isEmpty() -> "全部用户加载中…"
                    error != null && registeredCount == 0 -> error
                    query.isNotBlank() -> "共 $registeredCount 个注册用户，筛出 ${filtered.size} 个 · 点用户设置权限"
                    registeredCount > 0 -> "共 $registeredCount 个注册用户 · 点用户设置权限"
                    else -> "还没有注册用户，或名单还没同步"
                },
                fontSize = 12.sp,
                color = if (error != null && registeredCount == 0) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
        if (error != null && registeredCount > 0) {
            Text(
                "刷新失败：$error（下面是上次同步的名单）",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.error,
            )
        }
        when {
            loading && accounts.isEmpty() -> Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(AdminSpacing.SectionGap),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(12.dp))
                    Text("加载中…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                SkeletonRows(rows = 3, modifier = Modifier.fillMaxWidth())
            }
            filtered.isEmpty() -> EmptyStateView(
                title = when {
                    error != null && query.isBlank() -> "用户加载失败"
                    query.isBlank() -> "还没有用户"
                    else -> "没找到符合的用户"
                },
                subtitle = if (error != null && query.isBlank()) {
                    "下拉刷新重试。$error"
                } else if (query.isBlank()) {
                    "有人注册后，账号会出现在这里。"
                } else {
                    "换个账号名再搜搜。"
                },
                icon = Icons.Filled.People,
                modifier = Modifier.fillMaxWidth(),
            )
            else -> {
                filtered.take(visibleCount).forEachIndexed { index, account ->
                val rowKey = account.account.ifBlank { account.name }
                val expanded = expandedKey == rowKey
                StaggerEntrance(index) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(AdminInnerShape)
                            .bouncyClickable(pressedScale = 0.98f) {
                                expandedKey = if (expanded) null else rowKey
                            }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AccountAvatarImage(
                            name = account.name,
                            size = 40.dp,
                            sampleMaxPx = 128,
                            loadEnabled = account.hasAvatar,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    account.name,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                AccountBadges(account)
                            }
                            Text(
                                text = if (account.isRegistered) {
                                    "注册 ${account.formattedCreatedAt} · 最近登录 ${account.formattedLastSignInAt}"
                                } else {
                                    listOfNotNull(
                                        if (account.hasAvatar) "有头像" else null,
                                        if (account.syncPack != null) "有学习同步包" else null,
                                    ).joinToString(" · ").ifEmpty { "推断账号" }
                                },
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (account.account.isNotBlank()) {
                                Text(
                                    account.account,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Text(
                            text = if (expanded) "⌄" else "›",
                            fontSize = 18.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    AnimatedVisibility(
                        visible = expanded,
                        enter = fadeIn(tween(220)) + scaleIn(tween(220), initialScale = 0.97f),
                        exit = fadeOut(tween(160)) + scaleOut(tween(160), targetScale = 0.97f),
                    ) {
                        Column(
                            modifier = Modifier.padding(start = 52.dp, top = 4.dp, bottom = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            if (!account.isRegistered) {
                                Text(
                                    "推断账号不在注册名单里，不能在这里设权限；刷新全部用户后再看。",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                PermissionSwitchRow(
                                    label = "网盘进入",
                                    desc = "能进网盘看文件列表、下载文件（代替原来的邀请码）",
                                    account = account,
                                    perm = "drive",
                                    busyPermissionKey = busyPermissionKey,
                                    onSetPermission = onSetPermission,
                                )
                                PermissionSwitchRow(
                                    label = "网盘上传",
                                    desc = "能在网盘里上传文件；关掉就只能看和下载",
                                    account = account,
                                    perm = "drive_upload",
                                    busyPermissionKey = busyPermissionKey,
                                    onSetPermission = onSetPermission,
                                )
                                PermissionSwitchRow(
                                    label = "学习区",
                                    desc = "能进入学习区下载模块、画图案解锁",
                                    account = account,
                                    perm = "study",
                                    busyPermissionKey = busyPermissionKey,
                                    onSetPermission = onSetPermission,
                                )
                                var pendingReverify by remember(account.account) { mutableStateOf(false) }
                                if (pendingReverify) {
                                    AnimatedAlertDialog(
                                        title = "重新验证学习图案？",
                                        text = "${account.name} 下次进入学习区时需要重新绘制解锁图案。",
                                        confirmText = "确认",
                                        onConfirm = {
                                            pendingReverify = false
                                            onRequireReverify(account)
                                        },
                                        onDismiss = { pendingReverify = false },
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    InnerTonalPillButton(
                                        text = "重置学习验证",
                                        onClick = { pendingReverify = true },
                                    )
                                    Text(
                                        text = when {
                                            account.isAdmin -> "管理员拥有全部权限"
                                            !account.permissionsDeployed -> "权限服务暂未就绪"
                                            else -> "即时生效"
                                        },
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                // 删除用户：管理员不可删（不给按钮）；普通用户红色按钮 + 二次确认
                                if (account.isAdmin) {
                                    Text(
                                        "管理员账号不可删除。",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(top = 6.dp),
                                    )
                                } else {
                                    InnerTonalPillButton(
                                        text = if (deletingAccount == account.account) {
                                            "删除中…"
                                        } else {
                                            "删除用户"
                                        },
                                        onClick = { pendingDeleteUser = account },
                                        enabled = deletingAccount == null,
                                        busy = deletingAccount == account.account,
                                        containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.18f),
                                        contentColor = MaterialTheme.colorScheme.error,
                                        leadingIcon = Icons.Filled.DeleteOutline,
                                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                                    )
                                }
                            }
                            AccountFilesDetail(account = account, driveFiles = driveFiles)
                        }
                    }
                }
                }
                }
                if (filtered.size > visibleCount) {
                    BounceTextButton(onClick = { visibleCount += 30 }) {
                        Text(
                            "显示更多（已显示 $visibleCount / ${filtered.size}）",
                            fontSize = 13.sp,
                        )
                    }
                } else if (visibleCount > 30 && filtered.size > 30) {
                    BounceTextButton(onClick = { visibleCount = 30 }) {
                        Text("收起列表", fontSize = 13.sp)
                    }
                }
            }
        }
    }

    pendingDeleteUser?.let { target ->
        AnimatedAlertDialog(
            title = "删除用户 ${target.name}？",
            text = "账号 ${target.account}\n\n" +
                "删除后该用户无法再登录，权限记录一并清除，此操作无法恢复。" +
                "头像、学习同步包等文件不会自动删除。",
            confirmText = "删除用户",
            confirmColor = MaterialTheme.colorScheme.error,
            onConfirm = {
                pendingDeleteUser = null
                // 管理员不可删（按钮已隐藏，这里再兜底）
                if (!target.isAdmin) onDeleteUser(target)
            },
            onDismiss = { pendingDeleteUser = null },
        )
    }
}

@Composable
private fun AccountBadges(account: SiteAccount) {
    if (account.isAdmin) {
        AccountBadge("管理员 · 全部权限", MaterialTheme.colorScheme.error)
        return
    }
    if (account.kind.isNotBlank() && account.kind != "网站账号") {
        AccountBadge(account.kind, MaterialTheme.colorScheme.primary)
    }
    var any = false
    if (account.permDrive == true) { AccountBadge("网盘", Color(0xFF177A49)); any = true }
    if (account.permDriveUpload == true) { AccountBadge("可上传", Color(0xFF177A49)); any = true }
    if (account.permStudy == true) { AccountBadge("学习区", Color(0xFF177A49)); any = true }
    if (!any && account.isRegistered) {
        AccountBadge(
            if (account.permissionsDeployed) "无权限" else "权限未接上",
            MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun AccountBadge(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.18f))
            .padding(horizontal = 8.dp, vertical = 2.dp),
    ) {
        Text(text, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = color)
    }
}

@Composable
private fun PermissionSwitchRow(
    label: String,
    desc: String,
    account: SiteAccount,
    perm: String,
    busyPermissionKey: String?,
    onSetPermission: (SiteAccount, String, Boolean) -> Unit,
) {
    val value = account.permissionValue(perm)
    val busy = busyPermissionKey == "${account.account}:$perm"
    // 乐观状态：点下立刻变，不等服务端回包；保存结束（busy 落下）后清掉，
    // 成功时服务端值已更新为新值无缝接上，失败时自动回退到服务端旧值
    var optimistic by remember(account.account, perm) { mutableStateOf<Boolean?>(null) }
    var optimisticSawBusy by remember(account.account, perm) { mutableStateOf(false) }
    LaunchedEffect(busy) {
        if (busy && optimistic != null) {
            optimisticSawBusy = true
        } else if (!busy && optimistic != null && optimisticSawBusy) {
            // 保存结束：立即落定（成功接服务端新值，失败回退旧值）
            optimistic = null
            optimisticSawBusy = false
        }
    }
    LaunchedEffect(optimistic) {
        if (optimistic != null) {
            // 若上层忽略了这次点击（busy 永远不升起），超时回退防永久卡住
            delay(1000)
            if (!busy && !optimisticSawBusy) optimistic = null
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(desc, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (busy) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
        }
        Switch(
            checked = account.isAdmin || (optimistic ?: (value == true)),
            // 任一权限保存中禁用全部开关：上层同时只处理一个保存，
            // 别的开关点了也会被静默忽略，不如直接禁用防连切竞态；
            // 本行乐观值未落定前也不接受再次切换
            enabled = !account.isAdmin && value != null &&
                busyPermissionKey == null && optimistic == null,
            onCheckedChange = { next ->
                if (optimistic == null && busyPermissionKey == null) {
                    optimistic = next
                    onSetPermission(account, perm, next)
                }
            },
        )
    }
}

/**
 * 隐私说明查看：与网页端隐私说明（更新于 2026-12-19）同文，
 * 点开/收起。网页端改文案时这里要同步。
 */
/** 数据导出：留言 / 全部用户 / 操作日志生成 .csv 文件，走系统分享以附件发出去。 */
@Composable
private fun ExportCard(
    messageCount: Int,
    userCount: Int,
    logCount: Int,
    backdrop: Backdrop,
    darkTheme: Boolean,
    onExportMessages: () -> Unit,
    onExportUsers: () -> Unit,
    onExportOperationLog: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(backdrop, darkTheme, shape = AdminCardShape)
            .padding(AdminSpacing.CardPadding),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        CardTitle("导出 CSV")
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            InnerTonalPillButton(
                text = "留言",
                leadingIcon = Icons.Filled.Share,
                enabled = messageCount > 0,
                onClick = onExportMessages,
                modifier = Modifier.weight(1f),
            )
            InnerTonalPillButton(
                text = "用户",
                leadingIcon = Icons.Filled.Share,
                enabled = userCount > 0,
                onClick = onExportUsers,
                modifier = Modifier.weight(1f),
            )
            InnerTonalPillButton(
                text = "日志",
                leadingIcon = Icons.Filled.Share,
                enabled = logCount > 0,
                onClick = onExportOperationLog,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/**
 * 本地操作日志：权限/删除/公告等管理操作只记在本机（最近 200 条），
 * 换机或清数据就没了；服务端审计见 ServerAuditCard。
 */
@Composable
private fun OperationLogCard(
    entries: List<OperationLogEntry>,
    backdrop: Backdrop,
    darkTheme: Boolean,
    onClear: () -> Unit,
) {
    var visibleCount by rememberSaveable { mutableStateOf(8) }
    var pendingClear by remember { mutableStateOf(false) }
    // 日志在设置页滚动容器内没法嵌 LazyColumn，增量渲染代替一次性展开全部
    val visible = entries.take(visibleCount)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(spring(dampingRatio = 0.85f, stiffness = 380f))
            .liquidGlass(backdrop, darkTheme, shape = AdminCardShape)
            .padding(AdminSpacing.CardPadding),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Filled.History,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "操作日志",
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            if (entries.isNotEmpty()) {
                BounceTextButton(onClick = { pendingClear = true }) {
                    Text("清空", fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
                }
            }
        }
        Text(
            "只记在本机（最近 200 条），不上传。权限开关、删除留言/文件、公告、开屏开关都会记。",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (entries.isEmpty()) {
            Text(
                "还没有记录。做一次管理操作，这里就会有记录。",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            visible.forEach { entry ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                ) {
                    Box(
                        modifier = Modifier
                            .padding(top = 6.dp)
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(
                                if (entry.success) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.error,
                            ),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            entry.action + if (entry.success) "" else "（失败）",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (entry.detail.isNotBlank()) {
                            Text(
                                entry.detail,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Text(
                        entry.formattedTime,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (entries.size > visibleCount) {
                BounceTextButton(onClick = { visibleCount += 32 }) {
                    Text(
                        "展开更多（已显示 $visibleCount / ${entries.size} 条）",
                        fontSize = 13.sp,
                    )
                }
            } else if (visibleCount > 8 && entries.size > 8) {
                BounceTextButton(onClick = { visibleCount = 8 }) {
                    Text("收起", fontSize = 13.sp)
                }
            }
        }
    }
    if (pendingClear) {
        AnimatedAlertDialog(
            title = "清空操作日志？",
            text = "本机记录的 ${entries.size} 条操作日志会被删掉（服务端审计日志不受影响）。",
            confirmText = "清空",
            confirmColor = MaterialTheme.colorScheme.error,
            onConfirm = {
                pendingClear = false
                onClear()
            },
            onDismiss = { pendingClear = false },
        )
    }
}

/**
 * 服务端审计日志（admin_audit_log，只读，与 iOS/网页同一份）：
 * 三端管理操作都记在这里，换机不清。加载失败明说，不假装为空。
 */
@Composable
private fun ServerAuditCard(
    entries: List<ServerAuditEntry>?,
    error: String?,
    backdrop: Backdrop,
    darkTheme: Boolean,
) {
    var visibleCount by rememberSaveable { mutableStateOf(8) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(spring(dampingRatio = 0.85f, stiffness = 380f))
            .liquidGlass(backdrop, darkTheme, shape = AdminCardShape)
            .padding(AdminSpacing.CardPadding),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Filled.History,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "服务端审计日志",
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
        }
        Text(
            "只读。网页/安卓/iOS 三端管理操作统一记在服务端（最近 100 条）。",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        when {
            entries == null && error != null -> Text(
                "加载失败：$error，下拉刷新重试。",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.error,
            )
            entries == null -> Text(
                "加载中…",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            entries.isEmpty() -> Text(
                "服务端还没有审计记录。",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            else -> {
                entries.take(visibleCount).forEach { entry ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                entry.action.ifBlank { "操作" },
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            val sub = listOf(entry.actor, entry.target, entry.detail)
                                .filter { it.isNotBlank() }.joinToString(" · ")
                            if (sub.isNotBlank()) {
                                Text(
                                    sub,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Text(
                            entry.formattedTime,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (entries.size > visibleCount) {
                    BounceTextButton(onClick = { visibleCount += 32 }) {
                        Text(
                            "展开更多（已显示 $visibleCount / ${entries.size} 条）",
                            fontSize = 13.sp,
                        )
                    }
                } else if (visibleCount > 8 && entries.size > 8) {
                    BounceTextButton(onClick = { visibleCount = 8 }) {
                        Text("收起", fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun PrivacyCard(backdrop: Backdrop, darkTheme: Boolean) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(spring(dampingRatio = 0.85f, stiffness = 380f))
            .liquidGlass(backdrop, darkTheme, shape = AdminCardShape)
            .padding(AdminSpacing.CardPadding),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(AdminInnerShape)
                .bouncyClickable(pressedScale = 0.98f) { expanded = !expanded }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                CardTitle("隐私说明")
                Text(
                    "更新于 2026-12-19 · 使用网盘或学习同步前请先读完并同意",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = if (expanded) "⌄" else "›",
                fontSize = 18.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(tween(220)) + scaleIn(tween(220), initialScale = 0.97f),
            exit = fadeOut(tween(160)) + scaleOut(tween(160), targetScale = 0.97f),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                PrivacySection(
                    title = "1. 网盘是团队协作空间，不是个人存储",
                    body = "kotiya 网盘用于团队协作共享，不是个人私密存储。你上传到网盘的文件，" +
                        "管理员可以查看、下载、共享给其他成员、整理或删除；获得网盘权限的成员也能看到" +
                        "网盘里的文件列表并下载。上传即表示你同意上述共享查看。不要把身份证件、密码、" +
                        "银行卡、私人照片等个人隐私文件传进网盘。需要私密保存的文件请放在你自己的设备" +
                        "或个人云盘里。",
                )
                PrivacySection(
                    title = "2. 学习同步存什么",
                    body = "学习同步会把你的学习数据包（牌组、卡片、复习记录等）按账号上传到本站云存储，" +
                        "供你在不同设备之间恢复。管理员出于维护和排查问题，可以看到账号列表，以及同步包、" +
                        "头像等文件的存在、大小和时间；同步数据按账号分开存放，不要使用他人的账号同步，" +
                        "以免数据混淆。",
                )
                PrivacySection(
                    title = "3. 账号、头像和留言",
                    body = "注册只需要名字和密码，不收集邮箱和手机号。密码由后端服务加密保存，管理员看不到" +
                        "你的明文密码。头像会上传到云端并在站内显示，其他访客能看到。留言板内容是公开的，" +
                        "所有访客都能看到，管理员可以删除留言。开屏视频是否看过会按账号记录，避免重复播放。",
                )
                PrivacySection(
                    title = "4. 数据存在哪里",
                    body = "账号、留言、网盘文件和学习同步包存放在本站使用的云服务（Supabase）上，网站页面由 " +
                        "GitHub / Cloudflare 分发。登录状态、主题偏好等存在你设备的浏览器本地存储里；站内日志" +
                        "只保存在本机，只有你主动导出发送时别人才会看到。网盘文件按账号分开存放，" +
                        "下载走限时签名链接，链接过期后失效；但管理员仍可查看全部文件。所以再次提醒，" +
                        "网盘只放适合团队共享的文件。",
                )
                PrivacySection(
                    title = "5. 同意与撤回",
                    body = "点「同意并继续」后才能使用网盘和学习同步；不同意不影响浏览网站其他内容。同意状态" +
                        "保存在这台设备上，说明更新时会重新请你确认。想撤回同意、删除账号、网盘文件、学习" +
                        "同步包或留言，联系 kotiya（Telegram：@BABABA_J）处理。清除浏览器缓存只会清掉本机" +
                        "登录状态，不会删除云端数据。",
                )
                PrivacySection(
                    title = "6. 安全建议",
                    body = "请使用独立的强密码，不要和其他重要账号共用。发现账号或文件异常，及时联系 kotiya。",
                )
            }
        }
    }
}

@Composable
private fun PrivacySection(title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        Text(
            body,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * 用户详情（同步 iOS 分区）：学习同步、网盘单独两区。
 * 网盘只列能归属到本人的文件（路径含账号名/账号标识）；
 * 旧根目录无法归属的文件折叠在下面，不再整表混在每个用户里。
 */
@Composable
private fun AccountFilesDetail(account: SiteAccount, driveFiles: List<DriveFile>) {
    var visibleCount by rememberSaveable(account.account) { mutableStateOf(20) }
    var showUnowned by rememberSaveable(account.account) { mutableStateOf(false) }
    val keys = remember(account.uid, account.name, account.account) {
        listOf(account.uid, account.account, account.name)
            .map { it.trim().lowercase() }
            .filter { it.isNotBlank() }
            .distinct()
    }
    val ownFiles = remember(driveFiles, keys) {
        driveFiles.filter { file ->
            val parts = file.path.lowercase().split('/')
            val base = file.name.lowercase()
            keys.any { key -> parts.any { it == key } || base.startsWith("$key.") }
        }
    }
    val ownPaths = remember(ownFiles) { ownFiles.map { "${it.bucket}:${it.path}" }.toSet() }
    val unownedFiles = remember(driveFiles, ownPaths) {
        driveFiles.filterNot { "${it.bucket}:${it.path}" in ownPaths }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (account.hasAvatar) {
                AccountAvatarImage(name = account.name)
                Spacer(Modifier.width(12.dp))
            }
            Column {
                Text(
                    text = if (account.hasAvatar) "已设置头像" else "未设置头像",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                if (account.formattedAvatarTime.isNotBlank()) {
                    Text(
                        "头像更新 ${account.formattedAvatarTime}",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        // 学习同步单独一区
        Text("学习同步", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Text(
            DriveCategory.STUDY.note,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val pack = account.syncPack
        val meta = account.syncMeta
        if (pack == null && meta == null) {
            Text(
                "还没有同步包（没同步过学习数据）",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            if (pack != null) AccountFileLine(pack)
            if (meta != null) AccountFileLine(meta)
        }
        // 网盘单独一区：只看本人文件
        Text("网盘 · 本人文件 ${ownFiles.size} 个", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Text(
            "按个人目录归属；旧根目录文件无法判断归属，折叠在下方。",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (ownFiles.isEmpty()) {
            Text(
                "没有能归属到这个用户的网盘文件",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            ownFiles.take(visibleCount).forEach { file -> AccountFileLine(file) }
            if (ownFiles.size > visibleCount) {
                BounceTextButton(onClick = { visibleCount += 20 }) {
                    Text(
                        "显示更多（已显示 $visibleCount / ${ownFiles.size}）",
                        fontSize = 13.sp,
                    )
                }
            }
        }
        if (unownedFiles.isNotEmpty()) {
            BounceTextButton(onClick = { showUnowned = !showUnowned }) {
                Text(
                    if (showUnowned) {
                        "收起无法归属的文件"
                    } else {
                        "展开无法归属的文件（${unownedFiles.size} 个）"
                    },
                    fontSize = 13.sp,
                )
            }
            if (showUnowned) {
                unownedFiles.take(visibleCount).forEach { file -> AccountFileLine(file) }
            }
        }
    }
}

@Composable
private fun AccountFileLine(file: DriveFile) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = Icons.Filled.InsertDriveFile,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(file.name, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "${file.annotation} · ${file.formattedSize} · ${file.formattedTime}",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (file.isProtected) {
            Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = "受保护，只看不删",
                modifier = Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * 头像内存缓存（v2.8.12 性能）：旧版每行头像独立下载+解码，滚动/切页/
 * 刷新反复重来。现在进程内 LRU 缓存（上限约 8MB），命中直接显示；
 * 失败也记 60 秒负缓存，没头像的人不再每次重组都发两个请求。
 * 代价：用户刚换头像时后台最长 60 秒（失败记录）或本次进程内（成功缓存）
 * 可能还是旧图，重启 App 即刷新——管理后台可接受。
 */
private object AvatarCache {
    private val bitmaps = object : LruCache<String, androidx.compose.ui.graphics.ImageBitmap>(
        8 * 1024 * 1024,
    ) {
        override fun sizeOf(key: String, value: androidx.compose.ui.graphics.ImageBitmap): Int =
            value.width * value.height * 4
    }
    private val failures = HashMap<String, Long>()

    fun get(key: String): androidx.compose.ui.graphics.ImageBitmap? = bitmaps.get(key)

    fun put(key: String, bitmap: androidx.compose.ui.graphics.ImageBitmap) {
        bitmaps.put(key, bitmap)
        synchronized(failures) { failures.remove(key) }
    }

    fun recentlyFailed(key: String): Boolean = synchronized(failures) {
        val at = failures[key] ?: return false
        if (System.currentTimeMillis() - at < 60_000L) {
            true
        } else {
            failures.remove(key)
            false
        }
    }

    fun markFailed(key: String) {
        synchronized(failures) { failures[key] = System.currentTimeMillis() }
    }

    fun clear() {
        bitmaps.evictAll()
        synchronized(failures) { failures.clear() }
    }
}

/** 退出登录时清头像缓存，不跨账号保留。 */
fun clearAvatarCache() = AvatarCache.clear()

/** 头像下载并发上限：30 行同时拉图时不瞬时吃满内存。 */
private val avatarDownloadSemaphore = kotlinx.coroutines.sync.Semaphore(4)

/** 头像图：assets 公开桶直链优先、旧 drive 地址兜底，无图片库依赖；失败回退首字母。 */
@Composable
private fun AccountAvatarImage(
    name: String,
    size: Dp = 56.dp,
    sampleMaxPx: Int = 256,
    loadEnabled: Boolean = true,
) {
    val cacheKey = "$name@$sampleMaxPx"
    var bitmap by remember(name, sampleMaxPx, loadEnabled) {
        mutableStateOf(if (loadEnabled) AvatarCache.get(cacheKey) else null)
    }
    LaunchedEffect(name, sampleMaxPx, loadEnabled) {
        if (!loadEnabled || name.isBlank()) {
            bitmap = null
            return@LaunchedEffect
        }
        if (bitmap != null) return@LaunchedEffect
        if (AvatarCache.recentlyFailed(cacheKey)) return@LaunchedEffect
        val loaded = avatarDownloadSemaphore.withPermit { withContext(Dispatchers.IO) {
            try {
                val encoded = URLEncoder.encode("$name.jpg", "UTF-8").replace("+", "%20")
                val urls = listOf(
                    "https://zfiadjblxybzfgqmdsby.supabase.co" +
                        "/storage/v1/object/public/assets/avatars/$encoded",
                    "https://zfiadjblxybzfgqmdsby.supabase.co" +
                        "/storage/v1/object/public/drive/avatars/$encoded",
                )
                var result: androidx.compose.ui.graphics.ImageBitmap? = null
                for (url in urls) {
                    if (result != null) break
                    result = try {
                        val connection = URL(url).openConnection() as HttpURLConnection
                        connection.connectTimeout = 10_000
                        connection.readTimeout = 10_000
                        try {
                            if (connection.responseCode !in 200..299) null
                            else {
                                val bytes = connection.inputStream.use {
                                    readBytesLimited(it, 1 * 1024 * 1024)
                                }
                                bytes?.let {
                                    decodeSampledBitmap(
                                        it,
                                        maxWidth = sampleMaxPx,
                                        maxHeight = sampleMaxPx,
                                    )
                                }?.asImageBitmap()
                            }
                        } finally {
                            connection.disconnect()
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                        null
                    }
                }
                result
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }
        } }
        // 切页/退出后不再写状态（旧版 runCatching 吞取消，请求跑满超时）
        if (!isActive) return@LaunchedEffect
        if (loaded != null) {
            AvatarCache.put(cacheKey, loaded)
            bitmap = loaded
        } else {
            AvatarCache.markFailed(cacheKey)
        }
    }
    val loaded = bitmap
    if (loaded != null) {
        Image(
            bitmap = loaded,
            contentDescription = "$name 的头像",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size)
                .clip(CircleShape),
        )
    } else {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = name.firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                fontSize = if (size >= 56.dp) 20.sp else 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
fun DriveScreen(
    files: List<DriveFile>,
    ankiFiles: List<DriveFile>,
    trashFiles: List<DriveFile> = emptyList(),
    assetFiles: List<DriveFile> = emptyList(),
    // 头像文件合计（不在文件列表里展示，但占存储空间，用量要算上）
    avatarBytes: Long = 0L,
    loadError: String? = null,
    onResolveFileUrl: suspend (DriveFile) -> String = { "" },
    onDeleteTrashFile: (DriveFile) -> Unit = {},
    onClearTrash: () -> Unit = {},
    loading: Boolean,
    busy: Boolean,
    tier: WindowTier,
    backdrop: Backdrop,
    darkTheme: Boolean,
    onRefresh: () -> Unit,
    onGoUsers: () -> Unit = {},
    onDeleteFile: (DriveFile, (Boolean) -> Unit) -> Unit,
    onDeleteBatchFiles: (List<DriveFile>, (List<String>, List<String>) -> Unit) -> Unit =
        { _, callback -> callback(emptyList(), emptyList()) },
) {
    var pendingDelete by remember { mutableStateOf<DriveFile?>(null) }
    // 删除动画集合按完整 path 记（同名不同目录不误伤），成功后必须清理，
    // 否则之后上传的同名/同 path 新文件会永久不可见
    var deletingPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    // 批量删除（只限普通文件，受保护文件永不进选择）+ 文件预览
    // 选择状态横竖屏不丢；删除中状态不保存（理由同留言页）
    var selectionMode by rememberSaveable { mutableStateOf(false) }
    var selectedPaths by rememberSaveable(stateSaver = stringSetSaver) {
        mutableStateOf<Set<String>>(emptySet())
    }
    var pendingBatchDelete by remember { mutableStateOf(false) }
    var batchBusy by remember { mutableStateOf(false) }
    var previewFile by remember { mutableStateOf<DriveFile?>(null) }
    // 各分区限量渲染（页面在纵向滚动容器内没法嵌 LazyColumn）
    var ankiVisibleCount by rememberSaveable { mutableStateOf(30) }
    var protectedVisibleCount by rememberSaveable { mutableStateOf(30) }
    var normalVisibleCount by rememberSaveable { mutableStateOf(30) }
    var mediaVisibleCount by rememberSaveable { mutableStateOf(30) }
    var trashVisibleCount by rememberSaveable { mutableStateOf(30) }
    // 回收站清理二次确认：单个真删 / 清空全部
    var pendingTrashDelete by remember { mutableStateOf<DriveFile?>(null) }
    var pendingClearTrash by remember { mutableStateOf(false) }
    // 用量含 assets 系统文件（gate 视频）与头像：旧实现漏算这两部分，
    // 显示的已用/剩余都偏乐观。任一列表达到单次加载上限时实际用量
    // 只会更高，界面另有提示（见下方 usageTruncated 文案）。
    val totalBytes = remember(files, ankiFiles, trashFiles, assetFiles, avatarBytes) {
        files.sumOf { it.sizeBytes } + ankiFiles.sumOf { it.sizeBytes } +
            trashFiles.sumOf { it.sizeBytes } + assetFiles.sumOf { it.sizeBytes } +
            avatarBytes
    }
    val usageTruncated = files.size >= 100 || ankiFiles.size >= 100 ||
        trashFiles.size >= 100 || assetFiles.size >= 100
    // 分区：gate 视频等受保护文件只看不删（旧 drive 根目录 + 新 assets 桶），
    // 普通文件照常可删（移入回收站）
    val protectedFiles = remember(files, assetFiles) {
        files.filter { it.isProtected } + assetFiles
    }
    // 分类（同步 iOS）：媒体单独成区折叠，普通网盘文件默认展开
    val mediaFiles = remember(files) { files.filter { it.category == DriveCategory.MEDIA } }
    val normalFiles = remember(files) { files.filter { it.category == DriveCategory.FILES } }
    val selectableFiles = remember(mediaFiles, normalFiles) { mediaFiles + normalFiles }
    var expandedCategories by rememberSaveable(stateSaver = stringSetSaver) {
        mutableStateOf(
            DriveCategory.entries.filterNot { it.foldedByDefault }.map { it.name }.toSet(),
        )
    }
    fun toggleCategory(category: DriveCategory) {
        expandedCategories = if (category.name in expandedCategories) {
            expandedCategories - category.name
        } else {
            expandedCategories + category.name
        }
    }
    val totalCapacity = 1024L * 1024 * 1024

    // 选择集合对账：刷新后已不存在/变为受保护的 path 自动剔除，
    // 避免已选数对不上、确认后删到看不见的项。删除进行中不对账。
    LaunchedEffect(selectableFiles, batchBusy) {
        if (!batchBusy && selectedPaths.isNotEmpty()) {
            val visiblePaths = selectableFiles.map { it.path }.toSet()
            val reconciled = selectedPaths intersect visiblePaths
            if (reconciled != selectedPaths) selectedPaths = reconciled
        }
    }

    val inviteSection: @Composable (Modifier) -> Unit = { mod ->
        Column(modifier = mod, verticalArrangement = Arrangement.spacedBy(AdminSpacing.CardGap)) {
            StaggerEntrance(0) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                SectionTitle("网盘")
                BounceTextButton(onClick = onRefresh, enabled = !loading && !busy) { Text("同步线上内容") }
            }
            }
            StaggerEntrance(1) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(backdrop, darkTheme, shape = AdminCardShape)
                    .padding(AdminSpacing.CardPadding),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CardTitle("网盘权限")
                Text(
                    "不用邀请码，权限在「全部用户」里逐个开关。",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                InnerTonalPillButton(
                    text = "去全部用户设置权限",
                    leadingIcon = Icons.Filled.People,
                    onClick = onGoUsers,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            }

            StaggerEntrance(2) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(backdrop, darkTheme, shape = AdminCardShape)
                    .padding(AdminSpacing.CardPadding),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("已上传 ${formatBytes(totalBytes)}", fontSize = 13.sp)
                    Text(
                        "剩余公共空间 ${formatBytes((totalCapacity - totalBytes).coerceAtLeast(0))} / 1 GB",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)),
                ) {
                    val driveFraction by animateFloatAsState(
                        targetValue = (totalBytes.toFloat() / totalCapacity).coerceIn(0f, 1f),
                        animationSpec = tween(700),
                        label = "drive_usage_fraction",
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(driveFraction)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("共 ", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    RollingNumberText(
                        value = files.size + ankiFiles.size + trashFiles.size + assetFiles.size,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        " 个文件（含学习同步包 ${ankiFiles.size} 个、回收站 ${trashFiles.size} 个）",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (usageTruncated) {
                    Text(
                        "有列表达到单次加载上限 100 个，用量按已加载文件估算，实际可能更高。",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (loadError != null) {
                    Text(
                        "网盘加载失败：$loadError（显示的是上次成功加载的数据，下拉可重试）",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            }
        }
    }

    val listSection: @Composable (Modifier) -> Unit = { mod ->
        Column(modifier = mod, verticalArrangement = Arrangement.spacedBy(AdminSpacing.CardGap)) {
            // 学习同步分类：默认折叠，只看不删，防误删
            DriveCategoryHeader(
                category = DriveCategory.STUDY,
                files = ankiFiles,
                expanded = DriveCategory.STUDY.name in expandedCategories,
                onToggle = { toggleCategory(DriveCategory.STUDY) },
            )
            if (DriveCategory.STUDY.name in expandedCategories) {
            if (ankiFiles.size >= 100) {
                Text(
                    "已达到单次加载上限 100 个，可能还有学习同步包未显示。",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            when {
                loading && ankiFiles.isEmpty() -> Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(12.dp))
                        Text("学习同步包加载中…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    SkeletonRows(rows = 2, modifier = Modifier.fillMaxWidth())
                }
                ankiFiles.isEmpty() -> EmptyGlassBox(
                    text = if (loadError != null) "学习同步包加载失败" else "还没有学习同步包",
                    subtitle = if (loadError != null) {
                        "$loadError，下拉可以重试。"
                    } else {
                        "同步过学习数据后，同步包会出现在这里。"
                    },
                    backdrop = backdrop,
                    darkTheme = darkTheme,
                    icon = Icons.Filled.Cloud,
                )
                else -> {
                    ankiFiles.take(ankiVisibleCount).forEachIndexed { index, file ->
                    key(file.path) {
                        StaggerEntrance(index) {
                            DriveFileGlassCard(
                                file = file,
                                backdrop = backdrop,
                                darkTheme = darkTheme,
                                protectedLabel = "已保护",
                                onPreviewClick = if (file.previewKind != null) {
                                    { previewFile = file }
                                } else {
                                    null
                                },
                                onCardClick = if (file.previewKind != null) {
                                    { previewFile = file }
                                } else {
                                    null
                                },
                                onDeleteClick = {},
                            )
                        }
                    }
                    }
                    if (ankiFiles.size > ankiVisibleCount) {
                        BounceTextButton(onClick = { ankiVisibleCount += 30 }) {
                            Text(
                                "显示更多（已显示 $ankiVisibleCount / ${ankiFiles.size}）",
                                fontSize = 13.sp,
                            )
                        }
                    }
                }
            }

            }
            if (protectedFiles.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                DriveCategoryHeader(
                    category = DriveCategory.SYSTEM,
                    files = protectedFiles,
                    expanded = DriveCategory.SYSTEM.name in expandedCategories,
                    onToggle = { toggleCategory(DriveCategory.SYSTEM) },
                )
                if (DriveCategory.SYSTEM.name in expandedCategories) {
                protectedFiles.take(protectedVisibleCount).forEachIndexed { index, file ->
                    key(file.bucket + "/" + file.path) {
                        StaggerEntrance(index) {
                            DriveFileGlassCard(
                                file = file,
                                backdrop = backdrop,
                                darkTheme = darkTheme,
                                protectedLabel = "已保护",
                                onPreviewClick = if (file.previewKind != null) {
                                    { previewFile = file }
                                } else {
                                    null
                                },
                                onCardClick = if (file.previewKind != null) {
                                    { previewFile = file }
                                } else {
                                    null
                                },
                                onDeleteClick = {},
                            )
                        }
                    }
                }
                if (protectedFiles.size > protectedVisibleCount) {
                    BounceTextButton(onClick = { protectedVisibleCount += 30 }) {
                        Text(
                            "显示更多（已显示 $protectedVisibleCount / ${protectedFiles.size}）",
                            fontSize = 13.sp,
                        )
                    }
                }
                }
            }
            Spacer(Modifier.height(6.dp))
            DriveCategoryHeader(
                category = DriveCategory.FILES,
                files = normalFiles,
                expanded = DriveCategory.FILES.name in expandedCategories,
                onToggle = { toggleCategory(DriveCategory.FILES) },
            )
            if (DriveCategory.FILES.name in expandedCategories) {
            if (files.size >= 100) {
                Text(
                    "网盘列表已达到单次加载上限 100 个，可能还有文件未显示；" +
                        "批量删除只针对已加载的这些。",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            BatchDeleteBar(
                selectionMode = selectionMode,
                selectedCount = selectedPaths.size,
                totalCount = selectableFiles.size,
                busy = batchBusy,
                onToggleMode = {
                    selectionMode = !selectionMode
                    if (!selectionMode) selectedPaths = emptySet()
                },
                onSelectAll = {
                    selectedPaths = selectableFiles.filterNot { it.path in deletingPaths }
                        .map { it.path }.toSet()
                },
                onDeleteSelected = { pendingBatchDelete = true },
            )
            when {
                loading && normalFiles.isEmpty() -> Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(12.dp))
                        Text("网盘文件加载中…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    SkeletonRows(rows = 3, modifier = Modifier.fillMaxWidth())
                }
                normalFiles.isEmpty() -> EmptyGlassBox(
                    text = if (loadError != null) "网盘文件加载失败" else "网盘还是空的",
                    subtitle = if (loadError != null) {
                        "$loadError，下拉可以重试。"
                    } else {
                        "上传到网盘的文件会出现在这里。"
                    },
                    backdrop = backdrop,
                    darkTheme = darkTheme,
                    icon = Icons.Filled.InsertDriveFile,
                )
                else -> {
                    normalFiles.take(normalVisibleCount).forEachIndexed { index, file ->
                    key(file.path) {
                        AnimatedVisibility(
                            visible = file.path !in deletingPaths,
                            exit = shrinkVertically(tween(300)) + fadeOut(tween(250)) +
                                slideOutHorizontally(tween(300)) { it / 3 },
                        ) {
                            StaggerEntrance(index) {
                                DriveFileGlassCard(
                                    file = file,
                                    backdrop = backdrop,
                                    darkTheme = darkTheme,
                                    selectionMode = selectionMode,
                                    checked = file.path in selectedPaths,
                                    onPreviewClick = if (file.previewKind != null) {
                                        {
                                            if (!batchBusy && file.path !in deletingPaths) {
                                                previewFile = file
                                            }
                                        }
                                    } else {
                                        null
                                    },
                                    onCardClick = when {
                                        selectionMode -> {
                                            {
                                                // 删除中/批量删除中不可点选
                                                if (!batchBusy && file.path !in deletingPaths) {
                                                    selectedPaths =
                                                        if (file.path in selectedPaths) {
                                                            selectedPaths - file.path
                                                        } else {
                                                            selectedPaths + file.path
                                                        }
                                                }
                                            }
                                        }
                                        file.previewKind != null -> ({
                                            if (!batchBusy && file.path !in deletingPaths) {
                                                previewFile = file
                                            }
                                        })
                                        else -> null
                                    },
                                    onDeleteClick = {
                                        if (!batchBusy && file.path !in deletingPaths) {
                                            pendingDelete = file
                                        }
                                    },
                                )
                            }
                        }
                    }
                    }
                    if (normalFiles.size > normalVisibleCount) {
                        BounceTextButton(onClick = { normalVisibleCount += 30 }) {
                            Text(
                                "显示更多（已显示 $normalVisibleCount / ${normalFiles.size}）",
                                fontSize = 13.sp,
                            )
                        }
                    }
                }
            }

            }
            Spacer(Modifier.height(6.dp))
            DriveCategoryHeader(
                category = DriveCategory.MEDIA,
                files = mediaFiles,
                expanded = DriveCategory.MEDIA.name in expandedCategories,
                onToggle = { toggleCategory(DriveCategory.MEDIA) },
            )
            if (DriveCategory.MEDIA.name in expandedCategories) {
                if (mediaFiles.isEmpty()) {
                    EmptyGlassBox(
                        text = if (loadError != null) "媒体文件加载失败" else "还没有媒体文件",
                        subtitle = if (loadError != null) "$loadError，下拉可以重试。" else "上传的图片、视频、音频会出现在这里。",
                        backdrop = backdrop,
                        darkTheme = darkTheme,
                        icon = Icons.Filled.InsertDriveFile,
                    )
                } else {
                    mediaFiles.take(mediaVisibleCount).forEachIndexed { index, file ->
                        key(file.path) {
                            AnimatedVisibility(
                                visible = file.path !in deletingPaths,
                                exit = shrinkVertically(tween(300)) + fadeOut(tween(250)) +
                                    slideOutHorizontally(tween(300)) { it / 3 },
                            ) {
                                StaggerEntrance(index) {
                                    DriveFileGlassCard(
                                        file = file,
                                        backdrop = backdrop,
                                        darkTheme = darkTheme,
                                        selectionMode = selectionMode,
                                        checked = file.path in selectedPaths,
                                        onPreviewClick = if (file.previewKind != null && !selectionMode) {
                                            { if (!batchBusy && file.path !in deletingPaths) previewFile = file }
                                        } else {
                                            null
                                        },
                                        onCardClick = when {
                                            selectionMode -> ({
                                                if (!batchBusy && file.path !in deletingPaths) {
                                                    selectedPaths = if (file.path in selectedPaths) {
                                                        selectedPaths - file.path
                                                    } else {
                                                        selectedPaths + file.path
                                                    }
                                                }
                                            })
                                            file.previewKind != null -> ({
                                                if (!batchBusy && file.path !in deletingPaths) previewFile = file
                                            })
                                            else -> null
                                        },
                                        onDeleteClick = {
                                            if (!batchBusy && file.path !in deletingPaths) pendingDelete = file
                                        },
                                    )
                                }
                            }
                        }
                    }
                    if (mediaFiles.size > mediaVisibleCount) {
                        BounceTextButton(onClick = { mediaVisibleCount += 30 }) {
                            Text("显示更多（已显示 $mediaVisibleCount / ${mediaFiles.size}）", fontSize = 13.sp)
                        }
                    }
                }
            }
            // 分区之间 18dp = 列表卡间距 12dp + 这里 6dp
            Spacer(Modifier.height(6.dp))
            DriveCategoryHeader(
                category = DriveCategory.TRASH,
                files = trashFiles,
                expanded = DriveCategory.TRASH.name in expandedCategories,
                onToggle = { toggleCategory(DriveCategory.TRASH) },
                accentColor = MaterialTheme.colorScheme.error,
                trailing = if (trashFiles.isNotEmpty()) {
                    {
                        BounceTextButton(
                            onClick = { pendingClearTrash = true },
                            enabled = !busy && !batchBusy,
                        ) {
                            Text(
                                "清空",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                } else {
                    null
                },
            )
            if (DriveCategory.TRASH.name in expandedCategories) {
            if (trashFiles.isEmpty()) {
                EmptyGlassBox(
                    text = if (loadError != null) "回收站加载失败" else "回收站是空的",
                    subtitle = if (loadError != null) {
                        "下拉刷新重试。$loadError"
                    } else {
                        "删除的文件会先放这里，确认清理后才彻底删除。"
                    },
                    backdrop = backdrop,
                    darkTheme = darkTheme,
                    icon = Icons.Filled.DeleteOutline,
                )
            } else {
                trashFiles.take(trashVisibleCount).forEachIndexed { index, file ->
                    key(file.path) {
                        StaggerEntrance(index) {
                            DriveFileGlassCard(
                                file = file,
                                backdrop = backdrop,
                                darkTheme = darkTheme,
                                destructive = true,
                                onPreviewClick = if (file.previewKind != null) {
                                    { previewFile = file }
                                } else {
                                    null
                                },
                                onCardClick = if (file.previewKind != null) {
                                    { previewFile = file }
                                } else {
                                    null
                                },
                                onDeleteClick = {
                                    if (!busy && !batchBusy) pendingTrashDelete = file
                                },
                            )
                        }
                    }
                }
                if (trashFiles.size > trashVisibleCount) {
                    BounceTextButton(onClick = { trashVisibleCount += 30 }) {
                        Text(
                            "显示更多（已显示 $trashVisibleCount / ${trashFiles.size}）",
                            fontSize = 13.sp,
                        )
                    }
                }
            }
        }
        }
    }

    if (tier == WindowTier.EXPANDED) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            inviteSection(
                Modifier
                    .weight(0.45f)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 28.dp),
            )
            // 下拉刷新包在滚动容器外层（右栏文件列表）
            PullRefreshContainer(
                isRefreshing = loading,
                onRefresh = onRefresh,
                modifier = Modifier.weight(0.55f).fillMaxHeight(),
            ) {
                listSection(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 28.dp),
                )
            }
        }
    } else {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            PullRefreshContainer(
                isRefreshing = loading,
                onRefresh = onRefresh,
                modifier = Modifier
                    .fillMaxHeight()
                    .widthIn(max = if (tier == WindowTier.MEDIUM) 680.dp else 1000.dp)
                    .fillMaxWidth(),
            ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 112.dp),
                verticalArrangement = Arrangement.spacedBy(AdminSpacing.SectionGap),
            ) {
                inviteSection(Modifier.fillMaxWidth())
                listSection(Modifier.fillMaxWidth())
            }
            }
        }
    }

    pendingDelete?.let { file ->
        AnimatedAlertDialog(
            title = "删掉这个文件？",
            text = "${file.name}\n\n会先移到回收站，网盘里所有人同步看不到；" +
                "在回收站二次确认清理后才真删。",
            confirmText = "删除",
            confirmColor = MaterialTheme.colorScheme.error,
            onConfirm = {
                pendingDelete = null
                deletingPaths = deletingPaths + file.path
                selectedPaths = selectedPaths - file.path
                // 立即派发给上层 sessionScope（理由同留言删除）：切页不丢删除；
                // 无论成败都清出删除集合：成功时数据已移除不会闪回，
                // 失败时卡片放回来；不清会让同 path 新文件永久不可见
                onDeleteFile(file) {
                    deletingPaths = deletingPaths - file.path
                }
            },
            onDismiss = { pendingDelete = null },
        )
    }
    if (pendingBatchDelete) {
        AnimatedAlertDialog(
            title = "删掉选中的 ${selectedPaths.size} 个文件？",
            text = "只删普通文件，受保护的学习同步包/gate 视频不在选择范围内。" +
                "会先移到回收站，失败的会留在列表里。",
            confirmText = "批量删除",
            confirmColor = MaterialTheme.colorScheme.error,
            onConfirm = {
                pendingBatchDelete = false
                val targets = selectableFiles.filter {
                    it.path in selectedPaths && it.path !in deletingPaths
                }
                if (targets.isEmpty()) {
                    selectionMode = false
                    selectedPaths = emptySet()
                } else {
                    batchBusy = true
                    deletingPaths = deletingPaths + targets.map { it.path }
                    // 立即派发（理由同留言批量删除）：切页不丢删除
                    onDeleteBatchFiles(targets) { successPaths, failedPaths ->
                        batchBusy = false
                        // 成功/失败都按 path 清出删除集合（理由同单删）
                        deletingPaths =
                            deletingPaths - successPaths.toSet() - failedPaths.toSet()
                        selectedPaths = failedPaths.toSet()
                        if (failedPaths.isEmpty()) selectionMode = false
                    }
                }
            },
            onDismiss = { pendingBatchDelete = false },
        )
    }

    pendingTrashDelete?.let { file ->
        AnimatedAlertDialog(
            title = "彻底删掉这个文件？",
            text = "${file.name}\n\n这是回收站清理，删了找不回。",
            confirmText = "彻底删除",
            confirmColor = MaterialTheme.colorScheme.error,
            onConfirm = {
                pendingTrashDelete = null
                onDeleteTrashFile(file)
            },
            onDismiss = { pendingTrashDelete = null },
        )
    }
    if (pendingClearTrash) {
        AnimatedAlertDialog(
            title = "清空回收站？",
            text = "共 ${trashFiles.size} 个文件，全部彻底删除，找不回。",
            confirmText = "清空",
            confirmColor = MaterialTheme.colorScheme.error,
            onConfirm = {
                pendingClearTrash = false
                onClearTrash()
            },
            onDismiss = { pendingClearTrash = false },
        )
    }

    previewFile?.let { file ->
        DriveFilePreviewDialog(
            file = file,
            onResolveFileUrl = onResolveFileUrl,
            onDismiss = { previewFile = null },
        )
    }
}

@Composable
private fun DriveFileGlassCard(
    file: DriveFile,
    backdrop: Backdrop,
    darkTheme: Boolean,
    onDeleteClick: () -> Unit,
    protectedLabel: String? = null,
    // 回收站卡：淡红玻璃 + 红图标，删除是彻底删除，层级高于普通移入回收站
    destructive: Boolean = false,
    selectionMode: Boolean = false,
    checked: Boolean = false,
    onPreviewClick: (() -> Unit)? = null,
    onCardClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(
                backdrop = backdrop,
                darkTheme = darkTheme,
                shape = AdminCardShape,
                blurRadius = 12.dp,
                lensDepth = 14.dp,
                surfaceAlpha = if (darkTheme) 0.16f else 0.24f,
                tintColor = if (destructive) MaterialTheme.colorScheme.error else null,
            )
            .then(
                if (onCardClick != null) {
                    Modifier.bouncyClickable(pressedScale = 0.98f, tilt = true, onClick = onCardClick)
                } else {
                    Modifier
                },
            )
            .padding(horizontal = AdminSpacing.CompactCardPaddingHorizontal, vertical = AdminSpacing.CompactCardPaddingVertical),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selectionMode) {
            SelectionCheck(checked = checked)
            Spacer(Modifier.width(10.dp))
        }
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(
                    if (destructive) {
                        MaterialTheme.colorScheme.error.copy(alpha = 0.16f)
                    } else {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (destructive) {
                    Icons.Filled.DeleteOutline
                } else {
                    Icons.Filled.InsertDriveFile
                },
                contentDescription = null,
                tint = if (destructive) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.primary
                },
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = file.name,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = file.annotation,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = listOf(file.formattedSize, file.formattedTime)
                    .filter { it.isNotBlank() }
                    .joinToString(" · "),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (protectedLabel != null) {
            if (onPreviewClick != null) {
                BounceIconButton(onClick = onPreviewClick) {
                    Icon(
                        imageVector = Icons.Filled.Visibility,
                        contentDescription = "预览文件",
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f),
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = "受保护文件",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = protectedLabel,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            if (onPreviewClick != null && !selectionMode) {
                BounceIconButton(onClick = onPreviewClick) {
                    Icon(
                        imageVector = Icons.Filled.Visibility,
                        contentDescription = "预览文件",
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f),
                    )
                }
            }
            if (!selectionMode) {
                BounceIconButton(
                    onClick = onDeleteClick,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            MaterialTheme.colorScheme.error.copy(
                                alpha = if (destructive) 0.16f else 0.10f,
                            ),
                        ),
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = if (destructive) "彻底删除文件" else "删除文件",
                        tint = if (destructive) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.error.copy(alpha = 0.82f)
                        },
                    )
                }
            }
        }
    }
}


@Composable
private fun SiteStatusCard(
    sitePageVersion: String,
    messageTotal: Int?,
    loadError: String? = null,
    driveUsedBytes: Long,
    backdrop: Backdrop,
    darkTheme: Boolean,
) {
    val totalCapacity = 1024L * 1024 * 1024
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(spring(dampingRatio = 0.85f, stiffness = 380f))
            .liquidGlass(backdrop, darkTheme, shape = AdminCardShape)
            .padding(AdminSpacing.CardPadding),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        CardTitle("站点状态")
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("页面版本", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(sitePageVersion.ifBlank { if (loadError != null) "读取失败" else "读取中…" }, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("留言总数", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                messageTotal?.let { "$it 条" } ?: if (loadError != null) "读取失败" else "读取中…",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("网盘用量", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                "${formatBytes(driveUsedBytes)} / 1 GB",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)),
        ) {
            val statusFraction by animateFloatAsState(
                targetValue = (driveUsedBytes.toFloat() / totalCapacity).coerceIn(0f, 1f),
                animationSpec = tween(700),
                label = "site_status_fraction",
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(statusFraction)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
    }
}

/**
 * 网盘文件预览：drive 私有桶走签名 URL（onResolveFileUrl 现签，assets 直链），
 * 无图片库依赖。图片超过 12MB 不解码防爆内存；文本最多读 256KB 并标注截断。
 */
@Composable
private fun DriveFilePreviewDialog(
    file: DriveFile,
    onResolveFileUrl: suspend (DriveFile) -> String,
    onDismiss: () -> Unit,
) {
    var retryTick by remember(file.bucket, file.path) { mutableStateOf(0) }
    var loading by remember(file.bucket, file.path) { mutableStateOf(true) }
    var error by remember(file.bucket, file.path) { mutableStateOf<String?>(null) }
    var bitmap by remember(file.bucket, file.path) {
        mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null)
    }
    var textContent by remember(file.bucket, file.path) { mutableStateOf<String?>(null) }
    var truncated by remember(file.bucket, file.path) { mutableStateOf(false) }

    LaunchedEffect(file.bucket, file.path, retryTick) {
        loading = true
        error = null
        val kind = file.previewKind
        if (kind == PreviewKind.IMAGE && file.sizeBytes > 12L * 1024 * 1024) {
            error = "图片超过 12MB，暂不支持预览"
            loading = false
            return@LaunchedEffect
        }
        val readUrl = try {
            onResolveFileUrl(file)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ""
        }
        if (readUrl.isBlank() || !readUrl.startsWith("https://", ignoreCase = true)) {
            error = "无法获取预览地址，请重试"
            loading = false
            return@LaunchedEffect
        }
        val result = withContext(Dispatchers.IO) {
            try {
                val connection = URL(readUrl).openConnection() as HttpURLConnection
                connection.connectTimeout = 15_000
                connection.readTimeout = 15_000
                try {
                    val code = connection.responseCode
                    if (code !in 200..299) error("读取失败（$code）")
                    when (kind) {
                        PreviewKind.IMAGE -> {
                            val bytes = connection.inputStream.use {
                                readBytesLimited(it, 12 * 1024 * 1024)
                            } ?: error("图片超过 12MB，暂不支持预览")
                            val decoded = decodeSampledBitmap(
                                bytes,
                                maxWidth = 2048,
                                maxHeight = 2048,
                            ) ?: error("图片解码失败")
                            Result.success(decoded.asImageBitmap() to null)
                        }
                        PreviewKind.TEXT -> {
                            val limit = 256 * 1024
                            val bytes = connection.inputStream.use { input ->
                                val buffer = ByteArray(limit + 1)
                                var offset = 0
                                while (offset < buffer.size) {
                                    val read = input.read(buffer, offset, buffer.size - offset)
                                    if (read < 0) break
                                    offset += read
                                }
                                buffer.copyOf(offset)
                            }
                            Result.success(null to bytes)
                        }
                        null -> error("此文件不支持预览")
                    }
                } finally {
                    connection.disconnect()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Result.failure(e)
            }
        }
        result.onSuccess { (image, bytes) ->
            bitmap = image
            if (bytes != null) {
                truncated = bytes.size > 256 * 1024
                textContent = if (truncated) {
                    String(bytes.copyOf(256 * 1024), Charsets.UTF_8)
                } else {
                    String(bytes, Charsets.UTF_8)
                }
            }
        }.onFailure { e ->
            error = e.message ?: "预览失败"
        }
        loading = false
    }

    // 横屏屏高小：弹窗与内容区都按屏高限高，标题/关闭按钮始终在屏内不被裁切
    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    val maxContentHeight = minOf(480, (screenHeightDp * 0.58f).toInt())
        .coerceAtLeast(160).dp
    val maxDialogHeight = (screenHeightDp * 0.92f).toInt().coerceAtLeast(240).dp
    // 大文本分块：整段 256KB 塞进单个 Text 一次性排版会卡，改为分块懒加载
    val textChunks = remember(textContent) {
        textContent?.chunked(4000) ?: emptyList()
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = AdminLargeCardShape,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            shadowElevation = 10.dp,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxDialogHeight),
        ) {
            Column(
                modifier = Modifier.padding(AdminSpacing.CardPadding),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            file.name,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            "${file.path} · ${file.formattedSize}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BounceIconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "关闭预览")
                    }
                }
                when {
                    loading -> Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(vertical = 24.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            "正在读取文件…",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    error != null -> Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            error ?: "预览失败",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.error,
                        )
                        BounceTextButton(onClick = { retryTick++ }) {
                            Text("重试")
                        }
                    }
                    bitmap != null -> Image(
                        // 上面已判非空；用局部快照避免 !!（状态被并发改写也不 NPE）
                        bitmap = bitmap ?: androidx.compose.ui.graphics.ImageBitmap(1, 1),
                        contentDescription = file.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = maxContentHeight)
                            .clip(AdminInnerShape),
                    )
                    textContent != null -> Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = maxContentHeight)
                                .clip(AdminInnerShape)
                                .background(
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f),
                                ),
                            contentPadding = PaddingValues(14.dp),
                        ) {
                            itemsIndexed(textChunks, key = { idx, _ -> idx }) { _, chunk ->
                                SelectionContainer {
                                    Text(
                                        chunk,
                                        fontSize = 12.sp,
                                        lineHeight = 17.sp,
                                        fontFamily = FontFamily.Monospace,
                                    )
                                }
                            }
                        }
                        if (truncated) {
                            Text(
                                "仅显示前 256KB",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}
