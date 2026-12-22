package ci.kz.kotiya.admin

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowInsets as AndroidWindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import ci.kz.kotiya.admin.data.AdminDataParser
import ci.kz.kotiya.admin.data.AdminPrefs
import ci.kz.kotiya.admin.data.AdminTab
import ci.kz.kotiya.admin.data.ApiResult
import ci.kz.kotiya.admin.data.DriveFile
import ci.kz.kotiya.admin.data.GuestMessage
import ci.kz.kotiya.admin.data.ScheduledAnnouncement
import ci.kz.kotiya.admin.data.ServerAuditEntry
import ci.kz.kotiya.admin.data.SiteAccount
import ci.kz.kotiya.admin.data.SupabaseClient
import ci.kz.kotiya.admin.data.ThemeMode
import ci.kz.kotiya.admin.ui.components.AdminPink
import ci.kz.kotiya.admin.ui.components.BounceTextButton
import ci.kz.kotiya.admin.ui.components.EntranceVisibility
import ci.kz.kotiya.admin.ui.components.KoiAmbientBackdrop
import ci.kz.kotiya.admin.ui.components.StaggerEntrance
import ci.kz.kotiya.admin.ui.components.LaunchOverlay
import ci.kz.kotiya.admin.ui.components.LiquidBottomNavDock
import ci.kz.kotiya.admin.ui.components.LiquidTabletRightDock
import ci.kz.kotiya.admin.ui.components.WebPreviewDialog
import ci.kz.kotiya.admin.ui.components.WorldDotMapBackdrop
import ci.kz.kotiya.admin.ui.screens.AnnouncementScreen
import ci.kz.kotiya.admin.ui.screens.DriveScreen
import ci.kz.kotiya.admin.ui.screens.LoginScreen
import ci.kz.kotiya.admin.ui.screens.MessagesScreen
import ci.kz.kotiya.admin.ui.screens.SettingsScreen
import ci.kz.kotiya.admin.ui.screens.WindowTier
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {

    /** 长按快捷方式 / 小组件 / 通知点进来的目标，Compose 消费后清空。 */
    private val shortcutRequest = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            enableEdgeToEdge()
        } catch (_: Throwable) {
            // Ignore on OEM ROMs where edge-to-edge throws
        }
        requestHighRefreshRate()
        applyImmersiveMode()
        // 指纹锁开启时冷启动先上 FLAG_SECURE，解锁后由 Compose 按 unlocked 清除；
        // 避免刚打开就切后台时最近任务缩略图拍到后台内容。
        if (getSharedPreferences("admin", MODE_PRIVATE)
                .getBoolean("biometric_lock", false)
        ) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        shortcutRequest.value = intent?.action?.takeIf { it in SHORTCUT_ACTIONS }
        setContent {
            KotiyaAdminApp(
                shortcutAction = shortcutRequest.value,
                onShortcutConsumed = { shortcutRequest.value = null },
            )
        }
    }

    override fun onResume() {
        super.onResume()
        requestHighRefreshRate()
        applyImmersiveMode()
    }

    override fun onPause() {
        // 切后台前先上 FLAG_SECURE（仅指纹锁开启时），赶在系统拍最近任务
        // 缩略图之前；回前台解锁后 Compose 的 SideEffect 会清除，未解锁保持。
        if (getSharedPreferences("admin", MODE_PRIVATE)
                .getBoolean("biometric_lock", false)
        ) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        super.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applyImmersiveMode()
    }

    /** 申请屏幕最高刷新率（120Hz 等）：选同分辨率下刷新率最高的显示模式。 */
    private fun requestHighRefreshRate() {
        try {
            val disp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                display
            } else {
                @Suppress("DEPRECATION")
                windowManager.defaultDisplay
            } ?: return
            val current = disp.mode
            val best = disp.supportedModes
                .filter { it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight }
                .maxByOrNull { it.refreshRate } ?: return
            if (best.modeId != current.modeId) {
                val params = window.attributes
                params.preferredDisplayModeId = best.modeId
                window.attributes = params
            }
        } catch (_: Throwable) {
            // 个别 OEM 不支持时忽略，保持系统默认刷新率
        }
    }

    /** 全屏沉浸：隐藏状态栏/导航栏，边缘滑动临时唤出后自动收起。 */
    private fun applyImmersiveMode() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                window.setDecorFitsSystemWindows(false)
                window.insetsController?.let { controller ->
                    controller.hide(AndroidWindowInsets.Type.statusBars() or AndroidWindowInsets.Type.navigationBars())
                    controller.systemBarsBehavior =
                        WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                }
            } else {
                @Suppress("DEPRECATION")
                window.decorView.systemUiVisibility =
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                        View.SYSTEM_UI_FLAG_FULLSCREEN or
                        View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                        View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                        View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                        View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            }
        } catch (_: Throwable) {
            // 沉浸失败不影响使用
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        shortcutRequest.value = intent.action?.takeIf { it in SHORTCUT_ACTIONS }
    }

    companion object {
        const val ACTION_OPEN_MESSAGES = "ci.kz.kotiya.admin.action.OPEN_MESSAGES"
        const val ACTION_OPEN_DRIVE = "ci.kz.kotiya.admin.action.OPEN_DRIVE"
        const val ACTION_OPEN_PREVIEW = "ci.kz.kotiya.admin.action.OPEN_PREVIEW"
        private val SHORTCUT_ACTIONS = setOf(
            ACTION_OPEN_MESSAGES,
            ACTION_OPEN_DRIVE,
            ACTION_OPEN_PREVIEW,
        )
    }
}

@Composable
fun KotiyaAdminApp(
    shortcutAction: String? = null,
    onShortcutConsumed: () -> Unit = {},
) {
    val context = LocalContext.current
    val prefs = remember { AdminPrefs(context) }
    val client = remember { SupabaseClient(prefs) }
    val snackbarState = remember { mutableStateOf<String?>(null) }
    var snackbarMessage by snackbarState
    // 兜底异常处理：各 launch 的业务失败已走 ApiResult，但 prefs 落盘、
    // 操作日志、小组件刷新等同步代码若抛异常，未捕获会直接崩 App；
    // 这里统一转成提示（sessionScope 继承本 handler）。取消不经此处理。
    val scope = rememberCoroutineScope {
        CoroutineExceptionHandler { _, _ ->
            snackbarState.value = "操作失败，请重试"
        }
    }
    // 会话代次：退出登录/会话失效时递增（与 AdminPrefs 同步），旧代次的
    // sessionScope 随即取消，在途请求结果不再回填已清空的界面；
    // 配合 SupabaseClient 的 generation 写回校验，会话不会退出后复活。
    var uiSessionGeneration by remember { mutableStateOf(prefs.currentSessionGeneration()) }
    val sessionScope = remember(uiSessionGeneration) {
        CoroutineScope(scope.coroutineContext + Job(scope.coroutineContext[Job]))
    }
    DisposableEffect(sessionScope) {
        onDispose { sessionScope.cancel() }
    }

    var token by remember { mutableStateOf(prefs.token) }
    var email by remember { mutableStateOf(prefs.email) }
    var themeMode by remember { mutableStateOf(prefs.themeMode) }
    var siteUserName by remember { mutableStateOf(prefs.siteUserName) }
    var siteUserPassword by remember { mutableStateOf(prefs.siteUserPassword) }
    var activeTab by remember { mutableStateOf(AdminTab.MESSAGES) }

    var messages by remember { mutableStateOf<List<GuestMessage>>(emptyList()) }
    var announcement by remember { mutableStateOf("") }
    // 公告是否已成功读到过：没读到时空串是「未知」不是「已撤下」，
    // 读取失败误报已撤下会误导管理员以为横幅没了
    var announcementKnown by remember { mutableStateOf(false) }
    var announcementError by remember { mutableStateOf<String?>(null) }
    var siteStatusError by remember { mutableStateOf<String?>(null) }
    var gateError by remember { mutableStateOf<String?>(null) }
    var loadingMessages by remember { mutableStateOf(false) }
    var busyAuthOrAnnouncement by remember { mutableStateOf(false) }
    var launching by remember { mutableStateOf(true) }
    var showWebPreview by remember { mutableStateOf(false) }
    var driveFiles by remember { mutableStateOf(AdminDataParser.decodeDriveFiles(prefs.cachedDriveJson)) }
    var ankiFiles by remember { mutableStateOf(AdminDataParser.decodeDriveFiles(prefs.cachedAnkiJson)) }
    // drive 私有化：回收站（trash/，手动清理）+ assets 公开桶系统文件（gate）
    var trashFiles by remember { mutableStateOf(AdminDataParser.decodeDriveFiles(prefs.cachedTrashJson)) }
    var assetFiles by remember { mutableStateOf(AdminDataParser.decodeDriveFiles(prefs.cachedAssetsJson)) }
    var accounts by remember { mutableStateOf(AdminDataParser.decodeAccounts(prefs.cachedAccountsJson)) }
    var registeredUsers by remember { mutableStateOf(AdminDataParser.decodeAccounts(prefs.cachedUsersJson)) }
    var usersLoading by remember { mutableStateOf(false) }
    var usersError by remember { mutableStateOf<String?>(null) }
    // 各页加载错误（常驻到下次成功）：失败不再只弹一下提示就伪装成空数据
    var messagesError by remember { mutableStateOf<String?>(null) }
    var driveError by remember { mutableStateOf<String?>(null) }
    // 数据代次：写操作成功即递增对应代次；刷新在途期间代次变了，
    // 刷新结果（写之前的旧数据）丢弃并重拉，不覆盖刚写成功的结果
    // （如删留言后旧刷新把留言带回来、改权限后旧名单把开关打回去）。
    var messagesVersion by remember { mutableStateOf(0) }
    var driveVersion by remember { mutableStateOf(0) }
    var usersVersion by remember { mutableStateOf(0) }
    var gateVersion by remember { mutableStateOf(0) }
    var busyPermissionKey by remember { mutableStateOf<String?>(null) }
    // 正在删除的用户 account（防重复点删、按钮显示删除中）
    var deletingAccount by remember { mutableStateOf<String?>(null) }
    // 页面返回栈：返回键先回上一页，而不是直接退出 App
    var tabHistory by remember { mutableStateOf<List<AdminTab>>(emptyList()) }
    var sitePageVersion by remember { mutableStateOf("") }
    var messageTotal by remember { mutableStateOf<Int?>(null) }
    var loadingDrive by remember { mutableStateOf(false) }
    var gateEnabled by remember { mutableStateOf<Boolean?>(null) }
    var busyGate by remember { mutableStateOf(false) }
    // 本地操作日志（只存本机）+ 公告定时（服务端 scheduled_announcements 表，
    // pg_cron 到点发布，App 关闭也发；界面只展示最近一条 pending）
    var operationLogs by remember { mutableStateOf(prefs.loadOperationLog()) }
    // 服务端审计日志（admin_audit_log，只读；null=还没加载到，error 非空=加载失败）
    var serverAudit by remember { mutableStateOf<List<ServerAuditEntry>?>(null) }
    var serverAuditError by remember { mutableStateOf<String?>(null) }
    var scheduledList by remember { mutableStateOf<List<ScheduledAnnouncement>>(emptyList()) }
    val scheduledText get() = scheduledList.firstOrNull()?.text ?: ""
    val scheduledAt get() = scheduledList.firstOrNull()?.publishAtMillis ?: 0L
    // 无界面 busy 的在途标志：启动协程前同步置位、finally 复位，防竞态重复请求
    var messagesInFlight by remember { mutableStateOf(false) }
    var siteStatusInFlight by remember { mutableStateOf(false) }
    var gateLoadInFlight by remember { mutableStateOf(false) }
    var batchDeleteInFlight by remember { mutableStateOf(false) }
    var singleDeleteInFlight by remember { mutableStateOf(false) }
    var reverifyInFlight by remember { mutableStateOf(false) }
    // 普通账号保存验证的代次：只认最后一次保存的结果，旧验证不覆盖提示
    var siteUserVerifyGeneration by remember { mutableStateOf(0) }
    // 全部用户 = 注册名单（admin_list_users）+ 头像/同步包推断合并
    val mergedAccounts = remember(registeredUsers, accounts, ankiFiles) {
        AdminDataParser.mergeRegisteredAccounts(
            registeredUsers,
            AdminDataParser.mergeAccountsWithSyncPacks(accounts, ankiFiles),
        )
    }

    fun selectTab(target: AdminTab) {
        if (target == activeTab) return
        tabHistory = (tabHistory + activeTab).takeLast(12)
        activeTab = target
    }

    /** 记一条本地操作日志（权限/删除/公告等），落盘并刷新设置页列表。 */
    fun recordLog(action: String, detail: String, success: Boolean = true) {
        operationLogs = prefs.appendOperationLog(action, detail, success)
    }

    /**
     * CSV 导出为真 .csv 附件分享：写到 cache/exports/<时间戳>/<fileName>，
     * 经 FileProvider（authority 与 Manifest 的 ${applicationId}.fileprovider
     * 一致）生成 content:// URI，以 EXTRA_STREAM 发出并临时授权读。
     * 每次导出用独立时间戳子目录、文件名保持不变：接收应用异步读文件时
     * 不会被下一次导出覆盖；超过一天的旧导出目录顺手清理防堆积。
     * 不再带 EXTRA_TEXT，避免部分应用把 CSV 当纯文本粘贴而不是附件。
     * BOM 在 csv 字符串首字符，UTF-8 编码后即 EF BB BF，Excel 中文不乱码。
     */
    fun shareCsv(fileName: String, csv: String, logLabel: String) {
        // 生成文件/清理旧目录走 IO，不卡主线程；分享面板回主线程拉起
        scope.launch {
        val csvText = csv
        // 文件名只取最后一段，防路径穿越；确保以 .csv 结尾
        val safeName = fileName.substringAfterLast('/').substringAfterLast('\\')
            .ifBlank { "kotiya-export.csv" }
            .let { if (it.endsWith(".csv", ignoreCase = true)) it else "$it.csv" }
        val file = try {
            withContext(kotlinx.coroutines.Dispatchers.IO) {
            val exportsRoot = File(context.cacheDir, "exports")
            val dir = File(exportsRoot, System.currentTimeMillis().toString())
            check(dir.mkdirs() || dir.isDirectory) { "无法创建导出目录" }
            // 清理超过一天的旧导出（接收应用早已读完），失败不影响本次导出
            val cutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
            exportsRoot.listFiles()?.forEach { old ->
                if (old != dir && old.lastModified() < cutoff) old.deleteRecursively()
            }
            File(dir, safeName).apply { writeBytes(csvText.toByteArray(Charsets.UTF_8)) }
            }
        } catch (e: Exception) {
            snackbarMessage = "导出文件写入失败"
            recordLog("数据导出", "$logLabel：写入失败 ${e.message ?: ""}".trim(), success = false)
            return@launch
        }
        try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file,
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_SUBJECT, safeName)
                putExtra(Intent.EXTRA_TITLE, safeName)
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                // ClipData 带上 URI，帮部分 OEM 的分享面板把读授权传给接收应用
                clipData = ClipData.newUri(context.contentResolver, safeName, uri)
            }
            context.startActivity(Intent.createChooser(intent, "导出 $safeName"))
            recordLog("数据导出", "$logLabel（已打开分享面板）")
        } catch (e: Exception) {
            snackbarMessage = "没有可用的分享应用，导出失败"
            recordLog("数据导出", "$logLabel：${e.message ?: "无分享应用"}", success = false)
        }
        }
    }
    var busyDrive by remember { mutableStateOf(false) }
    var biometricEnabled by remember { mutableStateOf(prefs.biometricLockEnabled) }
    var notifyEnabled by remember { mutableStateOf(prefs.notifyNewMessages) }
    // 指纹锁：开启时冷启动先锁，退到后台再回来也要重新验证
    var unlocked by remember { mutableStateOf(!prefs.biometricLockEnabled) }
    var isForeground by remember { mutableStateOf(true) }
    // 回前台计数：触发 SideEffect 重跑，清除 onPause 上过的 FLAG_SECURE（已解锁时）
    var resumeTick by remember { mutableStateOf(0) }
    // 通知失败/权限被撤时基线挂起标记（落盘）：期间新留言不推进基线，
    // 重新开启通知后下一轮检查会补报这批，而不是被静默吞掉。
    val rawPrefs = remember {
        context.getSharedPreferences("admin", android.content.Context.MODE_PRIVATE)
    }
    var notifyBaselineHeld by remember {
        mutableStateOf(rawPrefs.getBoolean("notify_baseline_held", false))
    }
    val activity = context as? Activity

    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }

    // 界面优化方向：深灰底 + 粉红 #ff8a8a 点缀（浅色用深一号的粉保证对比度）
    val colorScheme = if (darkTheme) {
        darkColorScheme(
            primary = AdminPink,
            onPrimary = Color(0xFF2A0E12),
            secondary = Color(0xFFFFB3B3),
            background = Color(0xFF101016),
            surface = Color(0xFF1B1B24),
            surfaceVariant = Color(0xFF23232F),
            onBackground = Color(0xFFF5F2F3),
            onSurface = Color(0xFFF5F2F3),
            onSurfaceVariant = Color(0xFFB8B2B8),
        )
    } else {
        lightColorScheme(
            primary = Color(0xFFB92C3E),
            onPrimary = Color(0xFFFFFFFF),
            secondary = Color(0xFFC24352),
            background = Color(0xFFF7F3F4),
            surface = Color(0xFFFFFFFF),
            surfaceVariant = Color(0xFFF1E7E9),
            onBackground = Color(0xFF211A1C),
            onSurface = Color(0xFF211A1C),
            onSurfaceVariant = Color(0xFF6E6266),
        )
    }

    /**
     * 退出清理（手动退出与登录过期共用）。
     * 清：管理员会话、普通账号名/密码/登录态、定时公告、操作日志、
     * 小组件快照、通知基线与已弹通知、全部界面数据；指纹锁开启则重新上锁。
     * 留：主题、指纹锁/通知开关等用户设置、管理员邮箱（登录预填）。
     * 清完不再 recordLog，否则刚清的日志又会被写回一条。
     */
    fun setNotifyBaselineHeld(held: Boolean) {
        notifyBaselineHeld = held
        rawPrefs.edit().putBoolean("notify_baseline_held", held).apply()
    }

    fun performLogout(message: String?) {
        val hadSession = token != null
        // 递增代次并取消在途请求，旧结果不回填、会话不复活
        uiSessionGeneration = prefs.clearSession()
        prefs.clearSiteUser()
        siteUserName = ""
        siteUserPassword = ""
        prefs.clearScheduledAnnouncement() // 只清旧本地残留，服务端定时不随退出取消
        scheduledList = emptyList()
        prefs.clearOperationLog()
        operationLogs = emptyList()
        serverAudit = null
        serverAuditError = null
        prefs.lastSeenMessageId = 0
        setNotifyBaselineHeld(false)
        SiteStatusWidgetProvider.clearSnapshot(context)
        NewMessageNotifier.cancel(context)
        // 退出清残留：CSV 导出缓存与头像内存缓存不跨账号保留
        runCatching { File(context.cacheDir, "exports").deleteRecursively() }
        ci.kz.kotiya.admin.ui.screens.clearAvatarCache()
        loadingMessages = false
        messagesInFlight = false
        busyAuthOrAnnouncement = false
        loadingDrive = false
        busyDrive = false
        usersLoading = false
        busyGate = false
        busyPermissionKey = null
        deletingAccount = null
        siteStatusInFlight = false
        gateLoadInFlight = false
        batchDeleteInFlight = false
        singleDeleteInFlight = false
        reverifyInFlight = false
        siteUserVerifyGeneration++
        token = null
        showWebPreview = false
        messages = emptyList()
        announcement = ""
        announcementKnown = false
        announcementError = null
        siteStatusError = null
        gateError = null
        driveFiles = emptyList()
        ankiFiles = emptyList()
        trashFiles = emptyList()
        assetFiles = emptyList()
        accounts = emptyList()
        registeredUsers = emptyList()
        usersError = null
        messagesError = null
        driveError = null
        sitePageVersion = ""
        messageTotal = null
        gateEnabled = null
        tabHistory = emptyList()
        activeTab = AdminTab.MESSAGES
        biometricEnabled = prefs.biometricLockEnabled
        // 只有真退出/过期（原本有会话）才重新上锁；无会话时不把人锁在登录页外
        if (hadSession) {
            unlocked = !prefs.biometricLockEnabled
        }
        snackbarMessage = message
    }

    fun handleUnauthorized() {
        performLogout("登录已过期，请重新登录")
    }

    /**
     * 通知权限同步：每次检查都以系统实际状态为准（运行时权限 + 系统/渠道开关）。
     * 权限被撤但界面开关还开着时，同步关掉开关与落盘值，避免轮询与界面脱节。
     * 返回当前是否真的能弹通知。
     */
    fun syncNotifyPermissionState(announce: Boolean = true): Boolean {
        val canNotify = NewMessageNotifier.canNotify(context)
        if (!canNotify && notifyEnabled) {
            notifyEnabled = false
            prefs.notifyNewMessages = false
            if (announce) {
                snackbarMessage = "通知权限已被关闭，新留言通知已同步关闭"
            }
        }
        return canNotify
    }

    fun saveWidgetSnapshot() {
        // 退出/锁定后不写快照，防止退出清理后又被在途请求写回小组件
        if (token == null || !unlocked) return
        // 没有本轮确认过的数据就不写新时间，免得旧数配新「更新于」假新鲜；
        // 总数确认是 0 就写 0，不沿用旧值
        val total = messageTotal ?: messages.size.takeIf { messages.isNotEmpty() }
        if (total == null && sitePageVersion.isBlank()) return
        if (total != null && total >= 0) prefs.widgetMessageTotal = total
        if (sitePageVersion.isNotBlank()) prefs.widgetPageVersion = sitePageVersion
        prefs.widgetUpdatedAt = SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date())
        SiteStatusWidgetProvider.refreshAll(context)
    }

    fun loadMessages(silent: Boolean = false) {
        if (!unlocked || messagesInFlight) return
        // 每次检查通知都先核对系统权限，被撤则同步关界面开关；
        // 先记下原本想不想通知，权限被撤时基线挂起不推进。
        val notifyWanted = notifyEnabled
        val canNotifyNow = syncNotifyPermissionState()
        val versionAtStart = messagesVersion
        messagesInFlight = true
        if (!silent) loadingMessages = true
        sessionScope.launch {
            try {
                when (val res = client.fetchMessages()) {
                    is ApiResult.Success -> {
                        if (versionAtStart != messagesVersion) {
                            // 刷新在途期间有写操作成功：旧结果丢弃，稍后重拉
                            // （延时等 finally 清掉 in-flight 标志再发新请求）
                            sessionScope.launch {
                                delay(60)
                                loadMessages(silent)
                            }
                            return@launch
                        }
                        messagesError = null
                        // 入列前按 id 去重：重复 id 会让 LazyColumn 的 key 冲突崩溃
                        messages = res.data.distinctBy { it.id }
                        // 新留言检测：首次只记基线不通知；正在看留言页视为已见
                        val maxId = res.data.maxOfOrNull { it.id } ?: 0
                        val lastSeen = prefs.lastSeenMessageId
                        if (maxId > 0) {
                            if (lastSeen == 0) {
                                prefs.lastSeenMessageId = maxId
                            } else if (maxId > lastSeen) {
                                val viewingMessages =
                                    isForeground && activeTab == AdminTab.MESSAGES
                                if (viewingMessages) {
                                    prefs.lastSeenMessageId = maxId
                                    setNotifyBaselineHeld(false)
                                } else if (!notifyWanted && !notifyBaselineHeld) {
                                    prefs.lastSeenMessageId = maxId
                                } else if (!notifyWanted || !canNotifyNow) {
                                    // 想通知但权限没了/基线挂起中：不推进，等重新开启后补报
                                    setNotifyBaselineHeld(true)
                                } else {
                                    // 需要弹通知时，基线只在通知成功后推进；
                                    // 失败（权限被撤等）保留基线并同步关开关，
                                    // 不让这批新留言被静默吞掉。
                                    val newCount = res.data.count { it.id > lastSeen }
                                    val notified = NewMessageNotifier.notify(
                                        context,
                                        newCount,
                                        res.data.firstOrNull()?.displayName ?: "",
                                    )
                                    if (notified) {
                                        prefs.lastSeenMessageId = maxId
                                        setNotifyBaselineHeld(false)
                                    } else {
                                        setNotifyBaselineHeld(true)
                                        syncNotifyPermissionState()
                                    }
                                }
                            }
                        }
                        saveWidgetSnapshot()
                    }
                    ApiResult.Unauthorized -> handleUnauthorized()
                    is ApiResult.Error -> {
                        messagesError = res.message
                        if (!silent) snackbarMessage = res.message
                    }
                }
            } finally {
                messagesInFlight = false
                if (!silent) loadingMessages = false
            }
        }
    }

    fun loadAnnouncement() {
        if (!unlocked || busyAuthOrAnnouncement) return
        busyAuthOrAnnouncement = true
        sessionScope.launch {
            try {
                when (val res = client.fetchAnnouncement()) {
                    is ApiResult.Success -> {
                        announcement = res.data
                        announcementKnown = true
                        announcementError = null
                    }
                    ApiResult.Unauthorized -> handleUnauthorized()
                    is ApiResult.Error -> {
                        announcementError = res.message
                        snackbarMessage = res.message
                    }
                }
            } finally {
                busyAuthOrAnnouncement = false
            }
        }
    }

    fun loadDrive() {
        if (!unlocked || loadingDrive) return
        val versionAtStart = driveVersion
        loadingDrive = true
        sessionScope.launch {
            try {
                // 先全部拉完再统一回填：任一失败保留旧数据并记 driveError，
                // 不再半新半旧、也不把失败分区伪装成空。期间有写操作
                // 成功（代次变化）则整批丢弃重拉，不覆盖写结果。
                var firstError: String? = null
                var newDrive: List<DriveFile>? = null
                var newAnki: List<DriveFile>? = null
                var newAccounts: List<SiteAccount>? = null
                var newTrash: List<DriveFile>? = null
                var newAssets: List<DriveFile>? = null
                when (val res = client.listDriveFiles()) {
                    is ApiResult.Success -> newDrive = res.data
                    ApiResult.Unauthorized -> {
                        handleUnauthorized()
                        return@launch
                    }
                    is ApiResult.Error -> if (firstError == null) firstError = res.message
                }
                when (val res = client.listAnkiFiles()) {
                    is ApiResult.Success -> newAnki = res.data
                    ApiResult.Unauthorized -> {
                        handleUnauthorized()
                        return@launch
                    }
                    is ApiResult.Error -> if (firstError == null) firstError = res.message
                }
                when (val res = client.listAccounts()) {
                    is ApiResult.Success -> newAccounts = res.data
                    ApiResult.Unauthorized -> {
                        handleUnauthorized()
                        return@launch
                    }
                    is ApiResult.Error -> if (firstError == null) firstError = res.message
                }
                when (val res = client.listTrashFiles()) {
                    is ApiResult.Success -> newTrash = res.data
                    ApiResult.Unauthorized -> {
                        handleUnauthorized()
                        return@launch
                    }
                    is ApiResult.Error -> if (firstError == null) firstError = res.message
                }
                when (val res = client.listAssetFiles()) {
                    is ApiResult.Success -> newAssets = res.data
                    ApiResult.Unauthorized -> {
                        handleUnauthorized()
                        return@launch
                    }
                    is ApiResult.Error -> if (firstError == null) firstError = res.message
                }
                if (versionAtStart != driveVersion) {
                    sessionScope.launch {
                        delay(60)
                        loadDrive()
                    }
                    return@launch
                }
                // 任一分区失败整批不回填，避免半新半旧却宣称是旧数据
                if (firstError == null) {
                    if (newDrive != null) driveFiles = newDrive
                    if (newAnki != null) ankiFiles = newAnki
                    if (newAccounts != null) accounts = newAccounts
                    if (newTrash != null) trashFiles = newTrash
                    if (newAssets != null) assetFiles = newAssets
                    // 落盘缓存：下次进页先显示这份、后台再刷新，秒开不等网络
                    prefs.cachedDriveJson = AdminDataParser.encodeDriveFiles(driveFiles)
                    prefs.cachedAnkiJson = AdminDataParser.encodeDriveFiles(ankiFiles)
                    prefs.cachedTrashJson = AdminDataParser.encodeDriveFiles(trashFiles)
                    prefs.cachedAssetsJson = AdminDataParser.encodeDriveFiles(assetFiles)
                    prefs.cachedAccountsJson = AdminDataParser.encodeAccounts(accounts)
                }
                driveError = firstError
                if (firstError != null) snackbarMessage = firstError
            } finally {
                loadingDrive = false
            }
        }
    }

    fun loadSiteStatus() {
        if (!unlocked || siteStatusInFlight) return
        val versionAtStart = messagesVersion
        siteStatusInFlight = true
        sessionScope.launch {
            try {
                var firstError: String? = null
                when (val res = client.fetchSitePageVersion()) {
                    is ApiResult.Success -> sitePageVersion = res.data
                    is ApiResult.Error -> firstError = res.message
                    ApiResult.Unauthorized -> Unit
                }
                when (val res = client.fetchMessageCount()) {
                    // 期间删过留言（代次变化）则旧总数丢弃，不覆盖删除后的新总数
                    is ApiResult.Success ->
                        if (versionAtStart == messagesVersion) messageTotal = res.data
                    ApiResult.Unauthorized -> {
                        handleUnauthorized()
                        return@launch
                    }
                    is ApiResult.Error -> if (firstError == null) firstError = res.message
                }
                // 常驻错误态：失败不再让版本/总数永远停在「读取中…」
                siteStatusError = firstError
                if (firstError != null) snackbarMessage = firstError
                saveWidgetSnapshot()
            } finally {
                siteStatusInFlight = false
            }
        }
    }

    fun loadGate() {
        if (!unlocked || gateLoadInFlight) return
        val versionAtStart = gateVersion
        gateLoadInFlight = true
        sessionScope.launch {
            try {
                when (val res = client.fetchGateEnabled()) {
                    is ApiResult.Success ->
                        // 期间开关已被手动改成功：旧刷新结果不打回去
                        if (versionAtStart == gateVersion) {
                            gateEnabled = res.data
                            gateError = null
                        }
                    ApiResult.Unauthorized -> handleUnauthorized()
                    is ApiResult.Error -> {
                        gateError = res.message
                        snackbarMessage = res.message
                    }
                }
            } finally {
                gateLoadInFlight = false
            }
        }
    }

    fun loadUsers() {
        if (!unlocked || usersLoading) return
        val versionAtStart = usersVersion
        usersLoading = true
        sessionScope.launch {
            try {
                when (val res = client.listRegisteredUsers()) {
                    is ApiResult.Success -> {
                        if (versionAtStart != usersVersion) {
                            // 期间改权限/删用户成功：旧名单丢弃，稍后重拉
                            sessionScope.launch {
                                delay(60)
                                loadUsers()
                            }
                            return@launch
                        }
                        registeredUsers = res.data
                        prefs.cachedUsersJson = AdminDataParser.encodeAccounts(res.data)
                        usersError = null
                    }
                    ApiResult.Unauthorized -> handleUnauthorized()
                    // SQL 未跑等错误只显示在全部用户卡里，不每次刷新都弹提示打扰
                    is ApiResult.Error -> usersError = res.message
                }
            } finally {
                usersLoading = false
            }
        }
    }

    fun refreshAll() {
        // 锁定时不联网：解锁后 LaunchedEffect(token, unlocked) 会补一次刷新
        if (token == null || !unlocked) return
        syncNotifyPermissionState()
        loadMessages()
        loadAnnouncement()
        loadDrive()
        loadUsers()
        loadSiteStatus()
        loadGate()
        loadScheduledAnnouncements()
        loadServerAudit()
    }

    fun loadServerAudit() {
        if (token == null || !unlocked) return
        sessionScope.launch {
            when (val res = client.fetchServerAudit()) {
                is ApiResult.Success -> { serverAudit = res.data; serverAuditError = null }
                ApiResult.Unauthorized -> handleUnauthorized()
                is ApiResult.Error -> serverAuditError = res.message
            }
        }
    }

    /** 批量删留言：逐条删，成功的移除，失败的保留并汇总提示；结果记日志。 */
    fun deleteMessagesBatch(
        targets: List<GuestMessage>,
        onResult: (List<Int>, List<Int>) -> Unit,
    ) {
        if (!unlocked || batchDeleteInFlight || singleDeleteInFlight) {
            snackbarMessage = "正在处理，请稍候"
            onResult(emptyList(), targets.map { it.id })
            return
        }
        batchDeleteInFlight = true
        sessionScope.launch {
          try {
            val successIds = mutableListOf<Int>()
            val failedIds = mutableListOf<Int>()
            var unauthorized = false
            for ((index, msg) in targets.withIndex()) {
                when (val res = client.deleteMessage(msg.id)) {
                    is ApiResult.Success -> successIds += msg.id
                    ApiResult.Unauthorized -> {
                        unauthorized = true
                        // 用下标而非 indexOf：targets 里有相等元素时 indexOf 会找错位置
                        failedIds += targets.drop(index).map { it.id }
                        break
                    }
                    is ApiResult.Error -> failedIds += msg.id
                }
            }
            if (successIds.isNotEmpty()) {
                messagesVersion++
                messages = messages.filterNot { it.id in successIds }
                messageTotal = messageTotal?.minus(successIds.size)?.coerceAtLeast(0)
                saveWidgetSnapshot()
            }
            snackbarMessage = when {
                unauthorized -> "登录已过期，批量删除中断"
                failedIds.isEmpty() -> "已删除 ${successIds.size} 条留言"
                successIds.isEmpty() -> "批量删除失败，${failedIds.size} 条都没删掉"
                else -> "已删除 ${successIds.size} 条，${failedIds.size} 条失败"
            }
            recordLog(
                "批量删除留言",
                "成功 ${successIds.size} 条，失败 ${failedIds.size} 条",
                success = failedIds.isEmpty(),
            )
            onResult(successIds, failedIds)
            if (unauthorized) handleUnauthorized()
          } finally {
            batchDeleteInFlight = false
          }
        }
    }

    /** 批量删网盘普通文件：逐个删，受保护文件客户端已拦截；结果记日志。 */
    fun deleteFilesBatch(
        targets: List<DriveFile>,
        onResult: (List<String>, List<String>) -> Unit,
    ) {
        if (!unlocked || batchDeleteInFlight || singleDeleteInFlight) {
            snackbarMessage = "正在处理，请稍候"
            onResult(emptyList(), targets.map { it.path })
            return
        }
        batchDeleteInFlight = true
        busyDrive = true
        sessionScope.launch {
          try {
            val successPaths = mutableListOf<String>()
            val failedPaths = mutableListOf<String>()
            var unauthorized = false
            for ((index, file) in targets.withIndex()) {
                when (val res = client.deleteDriveFile(file.path)) {
                    is ApiResult.Success -> successPaths += file.path
                    ApiResult.Unauthorized -> {
                        unauthorized = true
                        failedPaths += targets.drop(index).map { it.path }
                        break
                    }
                    is ApiResult.Error -> failedPaths += file.path
                }
            }
            if (successPaths.isNotEmpty()) {
                driveVersion++
                driveFiles = driveFiles.filterNot { it.path in successPaths }
            }
            if (successPaths.isNotEmpty()) loadDrive()
            snackbarMessage = when {
                unauthorized -> "登录已过期，批量删除中断"
                failedPaths.isEmpty() -> "已移入回收站 ${successPaths.size} 个文件"
                successPaths.isEmpty() -> "批量删除失败，${failedPaths.size} 个都没删掉"
                else -> "已移入回收站 ${successPaths.size} 个，${failedPaths.size} 个失败"
            }
            recordLog(
                "批量删除文件（移入回收站）",
                "成功 ${successPaths.size} 个，失败 ${failedPaths.size} 个：" +
                    targets.joinToString("、") { it.name }.take(120),
                success = failedPaths.isEmpty(),
            )
            onResult(successPaths, failedPaths)
            if (unauthorized) handleUnauthorized()
          } finally {
            batchDeleteInFlight = false
            busyDrive = false
          }
        }
    }

    /** 回收站真删（单个/清空共用）：逐个删，失败保留；结果记日志。 */
    fun deleteTrashBatch(targets: List<DriveFile>) {
        if (!unlocked || batchDeleteInFlight || singleDeleteInFlight) {
            snackbarMessage = "正在处理，请稍候"
            return
        }
        batchDeleteInFlight = true
        busyDrive = true
        sessionScope.launch {
          try {
            val successPaths = mutableListOf<String>()
            val failedPaths = mutableListOf<String>()
            var unauthorized = false
            for ((index, file) in targets.withIndex()) {
                when (val res = client.deleteTrashFile(file.path)) {
                    is ApiResult.Success -> successPaths += file.path
                    ApiResult.Unauthorized -> {
                        unauthorized = true
                        failedPaths += targets.drop(index).map { it.path }
                        break
                    }
                    is ApiResult.Error -> failedPaths += file.path
                }
            }
            if (successPaths.isNotEmpty()) {
                driveVersion++
                trashFiles = trashFiles.filterNot { it.path in successPaths }
            }
            snackbarMessage = when {
                unauthorized -> "登录已过期，回收站清理中断"
                failedPaths.isEmpty() -> "回收站已清理 ${successPaths.size} 个文件"
                successPaths.isEmpty() -> "回收站清理失败，${failedPaths.size} 个都没删掉"
                else -> "已清理 ${successPaths.size} 个，${failedPaths.size} 个失败"
            }
            recordLog(
                "清理回收站",
                "成功 ${successPaths.size} 个，失败 ${failedPaths.size} 个",
                success = failedPaths.isEmpty(),
            )
            if (unauthorized) handleUnauthorized()
          } finally {
            batchDeleteInFlight = false
            busyDrive = false
          }
        }
    }

    /**
     * 发布/撤下公告核心（手动与定时共用），返回是否成功。
     * busy 标志由调用方在启动协程前同步置位、finally 复位，本函数不管 busy。
     * 定时发布成功后才清定时（且定时未被改/取消时才清）；失败保留定时待重试，
     * 不再先清后发导致失败即丢失。登录过期走退出清理，定时随退出一并清。
     */
    suspend fun publishAnnouncementCore(
        draft: String,
        fromSchedule: Boolean = false,
        scheduledAtMillis: Long = 0L,
        scheduledTextSnapshot: String? = null,
    ): Boolean {
        return when (val res = client.publishAnnouncement(draft)) {
            is ApiResult.Success -> {
                announcement = res.data
                announcementKnown = true
                announcementError = null
                snackbarMessage = when {
                    fromSchedule && res.data.isEmpty() -> "定时公告已撤下"
                    fromSchedule -> "定时公告已发布"
                    res.data.isEmpty() -> "公告已撤下"
                    else -> "公告已发布"
                }
                recordLog(
                    if (fromSchedule) "定时公告" else "公告",
                    if (res.data.isEmpty()) "撤下公告" else "发布「${res.data}」",
                )
                true
            }
            ApiResult.Unauthorized -> {
                recordLog("公告", "发布失败：登录已过期", success = false)
                handleUnauthorized()
                false
            }
            is ApiResult.Error -> {
                snackbarMessage = if (fromSchedule) {
                    "定时公告发布失败，已保留定时，稍后自动重试：${res.message}"
                } else {
                    res.message
                }
                recordLog(
                    if (fromSchedule) "定时公告" else "公告",
                    "发布失败：${res.message}",
                    success = false,
                )
                false
            }
        }
    }

    /** 立即发布/撤下公告（手动入口）。 */
    fun publishAnnouncementNow(
        draft: String,
        fromSchedule: Boolean = false,
        onResult: (Boolean) -> Unit = {},
    ) {
        if (!unlocked) {
            onResult(false)
            return
        }
        if (busyAuthOrAnnouncement) {
            snackbarMessage = "正在处理，请稍候"
            onResult(false)
            return
        }
        busyAuthOrAnnouncement = true
        sessionScope.launch {
            try {
                onResult(publishAnnouncementCore(draft, fromSchedule))
            } finally {
                busyAuthOrAnnouncement = false
            }
        }
    }

    /** 拉服务端定时列表；旧本地定时（废弃机制）首次迁移上表后清除，避免双发。 */
    fun loadScheduledAnnouncements() {
        if (token == null || !unlocked) return
        sessionScope.launch {
            val legacyAt = prefs.scheduledAnnouncementAt
            if (legacyAt > 0L) {
                when (client.createScheduledAnnouncement(prefs.scheduledAnnouncementText, legacyAt)) {
                    is ApiResult.Success -> {
                        prefs.clearScheduledAnnouncement()
                        recordLog("定时公告", "旧本地定时已迁移到服务端")
                    }
                    ApiResult.Unauthorized -> { handleUnauthorized(); return@launch }
                    is ApiResult.Error -> Unit // 迁移失败保留本地，下次刷新重试，不双发（本地执行器已删）
                }
            }
            when (val res = client.listScheduledAnnouncements()) {
                is ApiResult.Success -> scheduledList = res.data
                ApiResult.Unauthorized -> handleUnauthorized()
                is ApiResult.Error -> snackbarMessage = res.message
            }
        }
    }

    fun scheduleAnnouncement(draft: String, atMillis: Long) {
        if (atMillis <= System.currentTimeMillis()) {
            snackbarMessage = "定时时间已经过了，重新选一个"
            return
        }
        val clean = AdminDataParser.sanitizeAnnouncement(draft)
        sessionScope.launch {
            // 界面单条语义：更新定时 = 取消旧 pending 再建新，服务端仍支持多条（网页/iOS 可建多条）
            scheduledList.firstOrNull()?.let { client.cancelScheduledAnnouncement(it.id) }
            when (val res = client.createScheduledAnnouncement(clean, atMillis)) {
                is ApiResult.Success -> {
                    val whenText = SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date(atMillis))
                    snackbarMessage = "已设定 $whenText 发布（服务端定时，App 关闭也发）"
                    recordLog("定时公告", "设定 $whenText " + if (clean.isEmpty()) "撤下公告" else "发布「$clean」")
                    loadScheduledAnnouncements()
                }
                ApiResult.Unauthorized -> handleUnauthorized()
                is ApiResult.Error -> snackbarMessage = res.message
            }
        }
    }

    fun cancelScheduledAnnouncement() {
        val target = scheduledList.firstOrNull() ?: return
        sessionScope.launch {
            when (val res = client.cancelScheduledAnnouncement(target.id)) {
                is ApiResult.Success -> {
                    snackbarMessage = "定时公告已取消"
                    recordLog("定时公告", "取消定时")
                    loadScheduledAnnouncements()
                }
                ApiResult.Unauthorized -> handleUnauthorized()
                is ApiResult.Error -> snackbarMessage = res.message
            }
        }
    }

    // 登录后先锁则不联网，解锁（unlocked 变 true）时再补刷新
    LaunchedEffect(token, unlocked) {
        if (token != null && unlocked) {
            // 核验只过期做：token 未过期不探活、直接用缓存秒开后台刷新；
            // 过期才续期+探活，失效走重新登录。
            if (client.verifyAdminIfExpired()) {
                refreshAll()
            } else {
                handleUnauthorized()
            }
        }
    }

    LaunchedEffect(activeTab, token, unlocked) {
        if (token != null && unlocked && activeTab == AdminTab.DRIVE) {
            loadDrive()
        }
    }

    // 长按快捷方式 / 小组件 / 通知：登录且解锁后才跳页/开预览；
    // 未登录或锁定时不消费，登录/解锁后 effect 重跑再处理（预览不绕过指纹锁）。
    LaunchedEffect(shortcutAction, token, unlocked) {
        val action = shortcutAction ?: return@LaunchedEffect
        if (token == null || !unlocked) return@LaunchedEffect
        when (action) {
            MainActivity.ACTION_OPEN_MESSAGES -> selectTab(AdminTab.MESSAGES)
            MainActivity.ACTION_OPEN_DRIVE -> selectTab(AdminTab.DRIVE)
            MainActivity.ACTION_OPEN_PREVIEW -> showWebPreview = true
        }
        onShortcutConsumed()
    }

    // 退到后台：记录前台状态（通知判定）+ 指纹锁重新上锁
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> resumeTick++
                Lifecycle.Event.ON_START -> {
                    isForeground = true
                    // 回前台核对通知权限：在系统设置里被撤则同步关界面开关
                    syncNotifyPermissionState()
                }
                Lifecycle.Event.ON_STOP -> {
                    isForeground = false
                    if (prefs.biometricLockEnabled) {
                        unlocked = false
                        // 锁定时关掉网页预览，预览里的登录态不跨锁定保留
                        showWebPreview = false
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // 新留言前台轮询：开启通知、已登录且已解锁时每 5 分钟静默检查一次；
    // 每轮先核对系统通知权限，被撤则同步关开关并停轮询。
    LaunchedEffect(token, notifyEnabled, unlocked, isForeground) {
        if (token == null || !notifyEnabled || !unlocked || !isForeground) {
            return@LaunchedEffect
        }
        if (!syncNotifyPermissionState()) return@LaunchedEffect
        while (true) {
            delay(5 * 60 * 1000L)
            if (!isForeground) break
            if (!syncNotifyPermissionState()) break
            loadMessages(silent = true)
        }
    }

    // 通知权限：设置里开启时主动申请，拒绝则不开启并说明
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted && NewMessageNotifier.canNotify(context)) {
            notifyEnabled = true
            prefs.notifyNewMessages = true
            // 已有基线（含权限被撤时挂起的）保留，下一轮检查补报积压的新留言；
            // 从未建过基线才以当前最大 id 为起点，避免首次开启就报一堆旧的。
            if (prefs.lastSeenMessageId == 0) {
                prefs.lastSeenMessageId = messages.maxOfOrNull { it.id } ?: 0
            }
            snackbarMessage = "新留言通知已开启"
        } else {
            notifyEnabled = false
            prefs.notifyNewMessages = false
            snackbarMessage = if (granted) {
                "通知已被系统关闭，请到系统设置里允许后再开启"
            } else {
                "通知权限被拒绝，新留言通知未开启（可在系统设置里允许）"
            }
        }
    }

    fun onToggleNotify(next: Boolean) {
        if (!next) {
            notifyEnabled = false
            prefs.notifyNewMessages = false
            // 手动关：不挂起基线，当前已见的推进掉，之后不补报旧的
            setNotifyBaselineHeld(false)
            prefs.lastSeenMessageId = messages.maxOfOrNull { it.id } ?: prefs.lastSeenMessageId
            NewMessageNotifier.cancel(context)
            snackbarMessage = "新留言通知已关闭"
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !NewMessageNotifier.hasPermission(context)
        ) {
            notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        } else if (!NewMessageNotifier.canNotify(context)) {
            // 运行时权限有、但系统/渠道开关关着：申请权限没用，引导去系统设置
            notifyEnabled = false
            prefs.notifyNewMessages = false
            snackbarMessage = "通知已被系统关闭，请到系统设置里允许后再开启"
        } else {
            notifyEnabled = true
            prefs.notifyNewMessages = true
            // 已有基线（含权限被撤时挂起的）保留，下一轮检查补报积压的新留言；
            // 从未建过基线才以当前最大 id 为起点，避免首次开启就报一堆旧的。
            if (prefs.lastSeenMessageId == 0) {
                prefs.lastSeenMessageId = messages.maxOfOrNull { it.id } ?: 0
            }
            snackbarMessage = "新留言通知已开启"
        }
    }

    fun onToggleBiometric(next: Boolean) {
        val act = activity
        if (act == null) {
            snackbarMessage = "无法调起指纹验证"
            return
        }
        val (available, reason) = BiometricGate.availability(context)
        if (!available) {
            if (!next) {
                // 已在解锁状态内且生物识别不可用时允许关锁（否则硬件
                // 损坏后开关永远关不掉）；开启仍必须可用+验证。
                biometricEnabled = false
                prefs.biometricLockEnabled = false
                unlocked = true
                snackbarMessage = "指纹锁已关闭"
            } else {
                snackbarMessage = reason
            }
            return
        }
        // 开/关都先验证一次，防止别人拿着已解锁的手机关掉锁
        BiometricGate.authenticate(
            activity = act,
            title = if (next) "开启指纹锁" else "关闭指纹锁",
            subtitle = "验证指纹或锁屏密码",
            onSuccess = {
                biometricEnabled = next
                prefs.biometricLockEnabled = next
                unlocked = true
                snackbarMessage = if (next) "指纹锁已开启" else "指纹锁已关闭"
            },
            onError = { message -> snackbarMessage = message },
        )
    }

    fun tryUnlock() {
        val act = activity ?: return
        val (available, reason) = BiometricGate.availability(context)
        if (!available) {
            // fail-closed：生物识别不可用（硬件故障/录入被删/OEM 异常）
            // 绝不自动关锁放行——那等于指纹锁形同虚设，删掉录入就能进。
            // 保持锁定只提示原因；真进不去时用锁屏页「退出登录并关闭
            // 指纹锁」清会话逃生（数据不暴露，只是要重新登录）。
            snackbarMessage = "$reason，无法验证，保持锁定"
            return
        }
        BiometricGate.authenticate(
            activity = act,
            title = "kotiya 管理",
            subtitle = "验证指纹或锁屏密码进入后台",
            onSuccess = { unlocked = true },
            onError = { message -> snackbarMessage = message },
        )
    }

    // 提示条自动消失，不用每次手动点「知道了」
    LaunchedEffect(snackbarMessage) {
        if (snackbarMessage != null) {
            delay(4000)
            snackbarMessage = null
        }
    }

    // 返回逻辑：预览弹窗/锁屏/开屏时交给它们；其余先回上一页，没历史才退出
    BackHandler(
        enabled = token != null && unlocked && !launching && !showWebPreview &&
            tabHistory.isNotEmpty(),
    ) {
        activeTab = tabHistory.last()
        tabHistory = tabHistory.dropLast(1)
    }

    // 最近任务缩略图/截图：仅锁定时 FLAG_SECURE，解锁立即清除；
    // 切后台瞬间由 MainActivity.onPause 先上锁标志，赶在系统截图之前。
    SideEffect {
        // 读 resumeTick：回前台后重跑本 effect，已解锁则清除 onPause 的 FLAG_SECURE
        if (resumeTick < 0) return@SideEffect
        val act = activity
        if (act != null) {
            if (unlocked) {
                act.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            } else {
                act.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
    }

    MaterialTheme(colorScheme = colorScheme) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
            val baseBg = MaterialTheme.colorScheme.background
            // ambientBackdrop records ONLY the background Canvas so foreground cards safely refract it.
            val ambientBackdrop = rememberLayerBackdrop {
                drawRect(baseBg)
                drawContent()
            }
            // navBackdrop records background + foreground content so the sibling floating dock/rail safely refracts both.
            val navBackdrop = rememberLayerBackdrop {
                drawRect(baseBg)
                drawContent()
            }

            val widthDp = LocalConfiguration.current.screenWidthDp
            val heightDp = LocalConfiguration.current.screenHeightDp
            val tier = when {
                // 矮窗（横屏手机/上下分屏）即使够宽也不进双栏+右Dock，
                // 否则登录卡和 Dock 首尾会被裁出屏外
                widthDp >= 840 && heightDp >= 480 -> WindowTier.EXPANDED
                widthDp >= 600 -> WindowTier.MEDIUM
                else -> WindowTier.COMPACT
            }
            val showRail = tier == WindowTier.EXPANDED && token != null

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(baseBg),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .layerBackdrop(navBackdrop)
                        // 锁定时下层内容移出语义树，TalkBack 不能越过锁屏操作
                        .then(
                            if (!unlocked) {
                                Modifier.clearAndSetSemantics {}
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    // 氛围光（模糊）+ 点阵世界地图（清晰）一起录进 ambientBackdrop，
                    // 玻璃卡片能折射到地图点；地图本身不模糊，点阵保持锐利。
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .layerBackdrop(ambientBackdrop),
                    ) {
                        KoiAmbientBackdrop(darkTheme = darkTheme)
                        WorldDotMapBackdrop(darkTheme = darkTheme)
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .windowInsetsPadding(
                                WindowInsets.safeDrawing.only(
                                    WindowInsetsSides.Horizontal,
                                ),
                            )
                            .imePadding()
                            .padding(end = if (showRail) 96.dp else 0.dp),
                    ) {
                        StaggerEntrance(0) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    start = if (tier == WindowTier.EXPANDED) 24.dp else 20.dp,
                                    end = if (tier == WindowTier.EXPANDED) 24.dp else 20.dp,
                                    top = 16.dp,
                                ),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top,
                        ) {
                        Column {
                            Text(
                                text = "KOTIYA 管理",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 3.sp,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = if (token == null) {
                                        "kotiya 管理"
                                    } else {
                                        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
                                            in 5..10 -> "早上好"
                                            in 11..13 -> "中午好"
                                            in 14..18 -> "下午好"
                                            else -> "晚上好"
                                        }
                                    },
                                    fontSize = if (tier == WindowTier.EXPANDED) 38.sp else 34.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Spacer(Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .background(
                                            MaterialTheme.colorScheme.primary,
                                            CircleShape,
                                        ),
                                )
                            }
                        }
                        // 右上角实时时间（HH:mm，每分钟更新）
                        HeaderClock(expanded = tier == WindowTier.EXPANDED)
                        }
                        }
                        StaggerEntrance(1) {
                        Text(
                            text = if (token == null) {
                                "kotiya.kz.ci · 管理员登录"
                            } else {
                                when (activeTab) {
                                    AdminTab.MESSAGES -> "留言 · 看看大家说了什么"
                                    AdminTab.ANNOUNCEMENT -> "公告 · 首页横幅"
                                    AdminTab.DRIVE -> "网盘 · 文件 · 权限在全部用户"
                                    AdminTab.SETTINGS -> "设置 · 全部用户与权限"
                                } + " · v${BuildConfig.VERSION_NAME}"
                            },
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(
                                start = if (tier == WindowTier.EXPANDED) 24.dp else 20.dp,
                                bottom = 14.dp,
                            ),
                        )
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                        ) {
                            // 页面切换视差：新页大位移滑入，旧页只小位移+缩小退到后面，拉开景深。
                            // 只动画内容层，ambient/nav backdrop 结构不变。
                            // 按会话代次 key：退出登录代次递增，整棵内容树重建，
                            // 各页 rememberSaveable（搜索/选择/公告草稿/展开项）
                            // 不跨账号残留到下一个登录者
                            key(uiSessionGeneration) {
                            AnimatedContent(
                                targetState = if (token == null) null else activeTab,
                                transitionSpec = {
                                    // 按 Dock 顺序定向滑动：往后切从右进，往前切从左进；登录页视为最前
                                    val order = listOf<AdminTab?>(
                                        null,
                                        AdminTab.MESSAGES,
                                        AdminTab.ANNOUNCEMENT,
                                        AdminTab.DRIVE,
                                        AdminTab.SETTINGS,
                                    )
                                    val forward = order.indexOf(targetState) >= order.indexOf(initialState)
                                    val dir = if (forward) 1 else -1
                                    (fadeIn(tween(280)) +
                                        slideInHorizontally(
                                            spring(dampingRatio = 0.82f, stiffness = 320f),
                                        ) { dir * it / 4 } +
                                        slideInVertically(
                                            spring(dampingRatio = 0.82f, stiffness = 320f),
                                        ) { it / 20 } +
                                        scaleIn(
                                            spring(dampingRatio = 0.82f, stiffness = 320f),
                                            initialScale = 0.96f,
                                        ))
                                        .togetherWith(
                                            fadeOut(tween(180)) +
                                                slideOutHorizontally(tween(240)) { -dir * it / 12 } +
                                                slideOutVertically(tween(240)) { -it / 28 } +
                                                scaleOut(tween(240), targetScale = 0.94f),
                                        )
                                },
                                label = "page_switch",
                                modifier = Modifier.fillMaxSize(),
                            ) { screen ->
                            when (screen) {
                                null -> LoginScreen(
                                    initialEmail = email,
                                    busy = busyAuthOrAnnouncement,
                                    tier = tier,
                                    backdrop = ambientBackdrop,
                                    darkTheme = darkTheme,
                                    onLogin = { inputEmail, inputPassword ->
                                        if (!busyAuthOrAnnouncement) {
                                            busyAuthOrAnnouncement = true
                                            scope.launch {
                                              try {
                                                when (val res = client.login(inputEmail, inputPassword)) {
                                                is ApiResult.Success -> {
                                                    uiSessionGeneration =
                                                        prefs.currentSessionGeneration()
                                                    email = inputEmail
                                                    token = res.data
                                                    snackbarMessage = "登录成功"
                                                }
                                                ApiResult.Unauthorized ->
                                                    snackbarMessage = "登录失败，账号或密码不正确"
                                                is ApiResult.Error -> snackbarMessage = res.message
                                                }
                                              } finally {
                                                busyAuthOrAnnouncement = false
                                              }
                                            }
                                        }
                                    },
                                )

                                AdminTab.MESSAGES -> MessagesScreen(
                                    messages = messages,
                                    announcement = announcement,
                                    announcementKnown = announcementKnown,
                                    announcementError = announcementError,
                                    loading = loadingMessages,
                                    loadError = messagesError,
                                    tier = tier,
                                    backdrop = ambientBackdrop,
                                    darkTheme = darkTheme,
                                    onDelete = { msg, onResult ->
                                        if (!unlocked || singleDeleteInFlight || batchDeleteInFlight) {
                                            onResult(false)
                                        } else {
                                            singleDeleteInFlight = true
                                            sessionScope.launch {
                                              try {
                                                when (val res = client.deleteMessage(msg.id)) {
                                                is ApiResult.Success -> {
                                                    messagesVersion++
                                                    messages = messages.filterNot { it.id == msg.id }
                                                    messageTotal = messageTotal?.minus(1)?.coerceAtLeast(0)
                                                    saveWidgetSnapshot()
                                                    snackbarMessage = "留言已删除"
                                                    recordLog(
                                                        "删除留言",
                                                        "${msg.displayName}：${msg.text.take(60)}",
                                                    )
                                                    onResult(true)
                                                }
                                                ApiResult.Unauthorized -> {
                                                    handleUnauthorized()
                                                    onResult(false)
                                                }
                                                is ApiResult.Error -> {
                                                    snackbarMessage = res.message
                                                    recordLog(
                                                        "删除留言",
                                                        "${msg.displayName}：${res.message}",
                                                        success = false,
                                                    )
                                                    onResult(false)
                                                }
                                                }
                                              } finally {
                                                singleDeleteInFlight = false
                                              }
                                            }
                                        }
                                    },
                                    onDeleteBatch = { targets, onResult ->
                                        deleteMessagesBatch(targets, onResult)
                                    },
                                    onSnack = { snackbarMessage = it },
                                    onRefresh = { loadMessages() },
                                )

                                AdminTab.ANNOUNCEMENT -> AnnouncementScreen(
                                    currentAnnouncement = announcement,
                                    announcementKnown = announcementKnown,
                                    announcementError = announcementError,
                                    busy = busyAuthOrAnnouncement,
                                    tier = tier,
                                    backdrop = ambientBackdrop,
                                    darkTheme = darkTheme,
                                    onRefresh = { loadAnnouncement() },
                                    onPublish = { draft, onResult ->
                                        publishAnnouncementNow(draft, onResult = onResult)
                                    },
                                    scheduledText = scheduledText,
                                    scheduledAtMillis = scheduledAt,
                                    onSchedule = { draft, at -> scheduleAnnouncement(draft, at) },
                                    onCancelSchedule = { cancelScheduledAnnouncement() },
                                )

                                AdminTab.DRIVE -> DriveScreen(
                                    files = driveFiles,
                                    ankiFiles = ankiFiles,
                                    trashFiles = trashFiles,
                                    assetFiles = assetFiles,
                                    avatarBytes = mergedAccounts.sumOf { it.avatarSizeBytes },
                                    loadError = driveError,
                                    onResolveFileUrl = { file -> client.driveFileReadUrl(file) },
                                    onDeleteTrashFile = { file -> deleteTrashBatch(listOf(file)) },
                                    onClearTrash = { deleteTrashBatch(trashFiles) },
                                    loading = loadingDrive,
                                    busy = busyDrive,
                                    tier = tier,
                                    backdrop = ambientBackdrop,
                                    darkTheme = darkTheme,
                                    onRefresh = { loadDrive() },
                                    onGoUsers = { selectTab(AdminTab.SETTINGS) },
                                    onDeleteFile = { file, onResult ->
                                        if (!unlocked || singleDeleteInFlight || batchDeleteInFlight || busyDrive) {
                                            onResult(false)
                                        } else {
                                            singleDeleteInFlight = true
                                            busyDrive = true
                                            sessionScope.launch {
                                              try {
                                                when (val res = client.deleteDriveFile(file.path)) {
                                                is ApiResult.Success -> {
                                                    driveVersion++
                                                    driveFiles = driveFiles.filterNot { it.path == file.path }
                                                    snackbarMessage = "文件已移入回收站"
                                                    recordLog("删除文件（移入回收站）", file.path)
                                                    loadDrive()
                                                    onResult(true)
                                                }
                                                ApiResult.Unauthorized -> {
                                                    handleUnauthorized()
                                                    onResult(false)
                                                }
                                                is ApiResult.Error -> {
                                                    snackbarMessage = res.message
                                                    recordLog(
                                                        "删除文件（移入回收站）",
                                                        "${file.path}：${res.message}",
                                                        success = false,
                                                    )
                                                    onResult(false)
                                                }
                                                }
                                              } finally {
                                                singleDeleteInFlight = false
                                                busyDrive = false
                                              }
                                            }
                                        }
                                    },
                                    onDeleteBatchFiles = { targets, onResult ->
                                        deleteFilesBatch(targets, onResult)
                                    },
                                )

                                AdminTab.SETTINGS -> SettingsScreen(
                                    email = email,
                                    messageCount = messages.size,
                                    sitePageVersion = sitePageVersion,
                                    messageTotal = messageTotal,
                                    driveUsedBytes = driveFiles.sumOf { it.sizeBytes } +
                                        ankiFiles.sumOf { it.sizeBytes } +
                                        trashFiles.sumOf { it.sizeBytes } +
                                        assetFiles.sumOf { it.sizeBytes } +
                                        mergedAccounts.sumOf { it.avatarSizeBytes },
                                    accounts = mergedAccounts,
                                    usersLoading = usersLoading,
                                    usersError = usersError,
                                    busyPermissionKey = busyPermissionKey,
                                    onRefreshUsers = { loadUsers() },
                                    onSetPermission = { account, perm, enabled ->
                                        if (busyPermissionKey == null) {
                                            busyPermissionKey = "${account.account}:$perm"
                                            sessionScope.launch {
                                              try {
                                                when (val res = client.setUserPermission(
                                                    account.account, perm, enabled,
                                                )) {
                                                    is ApiResult.Success -> {
                                                        usersVersion++
                                                        registeredUsers = registeredUsers.map {
                                                            if (it.account == account.account) {
                                                                it.withPermission(perm, enabled)
                                                            } else {
                                                                it
                                                            }
                                                        }
                                                        snackbarMessage =
                                                            "已保存，下次对方进入时生效"
                                                        recordLog(
                                                            "修改权限",
                                                            "${account.name} " +
                                                                when (perm) {
                                                                    "drive" -> "网盘进入"
                                                                    "drive_upload" -> "网盘上传"
                                                                    "study" -> "学习区"
                                                                    else -> perm
                                                                } +
                                                                if (enabled) " 开" else " 关",
                                                        )
                                                    }
                                                    ApiResult.Unauthorized -> handleUnauthorized()
                                                    is ApiResult.Error -> {
                                                        snackbarMessage = res.message
                                                        recordLog(
                                                            "修改权限",
                                                            "${account.name} $perm：${res.message}",
                                                            success = false,
                                                        )
                                                    }
                                                }
                                              } finally {
                                                busyPermissionKey = null
                                              }
                                            }
                                        }
                                    },
                                    onRequireReverify = { account ->
                                        if (!unlocked || reverifyInFlight) {
                                            snackbarMessage = "正在处理，请稍候"
                                        } else {
                                            reverifyInFlight = true
                                            sessionScope.launch {
                                              try {
                                                when (val res =
                                                    client.requireStudyReverify(account.name)) {
                                                is ApiResult.Success -> {
                                                    snackbarMessage =
                                                        "已要求 ${account.name} 再次验证，下次进入学习区生效"
                                                    recordLog(
                                                        "学习再次验证",
                                                        "要求 ${account.name} 再次验证图案",
                                                    )
                                                }
                                                ApiResult.Unauthorized -> handleUnauthorized()
                                                is ApiResult.Error -> {
                                                    snackbarMessage = res.message
                                                    recordLog(
                                                        "学习再次验证",
                                                        "${account.name}：${res.message}",
                                                        success = false,
                                                    )
                                                }
                                                }
                                              } finally {
                                                reverifyInFlight = false
                                              }
                                            }
                                        }
                                    },
                                    deletingAccount = deletingAccount,
                                    onDeleteUser = { account ->
                                        when {
                                            account.isAdmin ->
                                                snackbarMessage = "管理员账号不可删除"
                                            !unlocked || deletingAccount != null ->
                                                snackbarMessage = "正在处理，请稍候"
                                            else -> {
                                                deletingAccount = account.account
                                                sessionScope.launch {
                                                  try {
                                                    when (val res = client.deleteUser(account.account)) {
                                                        is ApiResult.Success -> {
                                                            usersVersion++
                                                            // 先本地移除再刷新名单，与服务端对齐
                                                            registeredUsers = registeredUsers.filterNot {
                                                                it.account == account.account
                                                            }
                                                            snackbarMessage = "已删除用户 ${account.name}"
                                                            recordLog(
                                                                "删除用户",
                                                                "${account.name}（${account.account}）",
                                                            )
                                                            loadUsers()
                                                        }
                                                        ApiResult.Unauthorized -> handleUnauthorized()
                                                        is ApiResult.Error -> {
                                                            snackbarMessage = res.message
                                                            recordLog(
                                                                "删除用户",
                                                                "${account.name}：${res.message}",
                                                                success = false,
                                                            )
                                                        }
                                                    }
                                                  } finally {
                                                    deletingAccount = null
                                                  }
                                                }
                                            }
                                        }
                                    },
                                    driveFiles = driveFiles.filterNot { it.isProtected },
                                    hasAnnouncement = if (announcementKnown) announcement.isNotBlank() else null,
                                    announcementError = announcementError,
                                    siteStatusError = siteStatusError,
                                    gateError = gateError,
                                    themeMode = themeMode,
                                    tier = tier,
                                    backdrop = ambientBackdrop,
                                    darkTheme = darkTheme,
                                    onSelectTheme = { mode ->
                                        themeMode = mode
                                        prefs.themeMode = mode
                                    },
                                    onJumpTab = { target -> selectTab(target) },
                                    onRefreshAll = {
                                        refreshAll()
                                        snackbarMessage = "正在同步站点数据..."
                                    },
                                    siteUserName = siteUserName,
                                    siteUserPassword = siteUserPassword,
                                    onSaveSiteUser = { name, password ->
                                        siteUserName = name.trim()
                                        siteUserPassword = password
                                        prefs.siteUserName = name.trim()
                                        prefs.siteUserPassword = password
                                        // 账号变更后旧登录态作废，下次预览重新换 token
                                        prefs.siteUserJson = null
                                        prefs.siteUserExpiresAt = 0L
                                        if (name.isBlank()) {
                                            siteUserVerifyGeneration++
                                            snackbarMessage = "已清除普通账号，预览不再自动登录普通账号"
                                        } else {
                                            // 保存即验证：当场换一次 token，失败直接报原因，
                                            // 不再等打开预览才静默不生效。
                                            snackbarMessage = "普通账号已保存，正在验证登录..."
                                            val verifyGeneration = ++siteUserVerifyGeneration
                                            sessionScope.launch {
                                                val json = client.siteUserJsonForPreview(forceRefresh = true)
                                                // 只认最后一次保存的验证结果，旧验证不覆盖
                                                if (verifyGeneration != siteUserVerifyGeneration) {
                                                    return@launch
                                                }
                                                snackbarMessage = if (json != null) {
                                                    "普通账号验证成功，打开预览自动登录"
                                                } else {
                                                    client.siteUserLastError ?: "普通账号验证失败"
                                                }
                                            }
                                        }
                                    },
                                    gateEnabled = gateEnabled,
                                    gateBusy = busyGate,
                                    onToggleGate = { next ->
                                        if (!unlocked || busyGate) {
                                            snackbarMessage = "正在处理，请稍候"
                                        } else {
                                            busyGate = true
                                            sessionScope.launch {
                                              try {
                                                when (val res = client.updateGateEnabled(next)) {
                                                is ApiResult.Success -> {
                                                    gateVersion++
                                                    gateEnabled = res.data
                                                    snackbarMessage = if (res.data) {
                                                        "开屏视频已启用，访客刷新后生效"
                                                    } else {
                                                        "开屏视频已关闭，访客刷新后生效"
                                                    }
                                                    recordLog(
                                                        "开屏开关",
                                                        if (res.data) "启用开屏视频" else "关闭开屏视频",
                                                    )
                                                }
                                                ApiResult.Unauthorized -> handleUnauthorized()
                                                is ApiResult.Error -> {
                                                    snackbarMessage = res.message
                                                    recordLog(
                                                        "开屏开关",
                                                        res.message,
                                                        success = false,
                                                    )
                                                }
                                                }
                                              } finally {
                                                busyGate = false
                                              }
                                            }
                                        }
                                    },
                                    biometricEnabled = biometricEnabled,
                                    onToggleBiometric = { onToggleBiometric(it) },
                                    notifyEnabled = notifyEnabled,
                                    onToggleNotify = { onToggleNotify(it) },
                                    operationLogs = operationLogs,
                                    serverAudit = serverAudit,
                                    serverAuditError = serverAuditError,
                                    onClearOperationLog = {
                                        prefs.clearOperationLog()
                                        operationLogs = emptyList()
                                        snackbarMessage = "操作日志已清空"
                                    },
                                    onExportMessages = {
                                        shareCsv(
                                            "kotiya-留言.csv",
                                            AdminDataParser.messagesCsv(messages),
                                            "留言 ${messages.size} 条",
                                        )
                                    },
                                    onExportUsers = {
                                        shareCsv(
                                            "kotiya-用户.csv",
                                            AdminDataParser.usersCsv(mergedAccounts),
                                            "用户 ${mergedAccounts.size} 个",
                                        )
                                    },
                                    onExportOperationLog = {
                                        shareCsv(
                                            "kotiya-操作日志.csv",
                                            AdminDataParser.operationLogCsv(operationLogs),
                                            "操作日志 ${operationLogs.size} 条",
                                        )
                                    },
                                    onOpenWebPreview = {
                                        if (unlocked) {
                                            showWebPreview = true
                                        } else {
                                            snackbarMessage = "后台已锁定，解锁后再打开预览"
                                        }
                                    },
                                    onLogout = { performLogout("已退出登录") },
                                )
                            }
                            }
                            }
                        }
                    }
                }

                if (token != null) {
                    val isRefreshing = loadingMessages || busyAuthOrAnnouncement || loadingDrive || busyDrive || usersLoading
                    if (showRail) {
                        EntranceVisibility(
                            enter = fadeIn(tween(350)) + slideInHorizontally(tween(420)) { it },
                            label = "right_dock_entrance",
                            modifier = Modifier.align(Alignment.CenterEnd),
                        ) {
                        LiquidTabletRightDock(
                            activeTab = activeTab,
                            loading = isRefreshing,
                            backdrop = navBackdrop,
                            darkTheme = darkTheme,
                            onSelectTab = { selectTab(it) },
                            onRefresh = {
                                refreshAll()
                                snackbarMessage = "正在刷新站点数据..."
                            },
                            modifier = Modifier
                                .navigationBarsPadding()
                                .displayCutoutPadding()
                                .padding(end = 16.dp),
                        )
                        }
                    } else {
                        EntranceVisibility(
                            enter = fadeIn(tween(350)) + slideInVertically(tween(420)) { it },
                            label = "bottom_dock_entrance",
                            modifier = Modifier.align(Alignment.BottomCenter),
                        ) {
                        LiquidBottomNavDock(
                            activeTab = activeTab,
                            loading = isRefreshing,
                            backdrop = navBackdrop,
                            darkTheme = darkTheme,
                            onSelectTab = { selectTab(it) },
                            onRefresh = {
                                refreshAll()
                                snackbarMessage = "正在刷新站点数据..."
                            },
                            modifier = Modifier
                                .navigationBarsPadding()
                                .padding(horizontal = 20.dp, vertical = 14.dp)
                                .widthIn(max = 440.dp)
                                .fillMaxWidth(),
                        )
                        }
                    }
                }

                var lastSnackbar by remember { mutableStateOf("") }
                LaunchedEffect(snackbarMessage) {
                    snackbarMessage?.let { lastSnackbar = it }
                }
                AnimatedVisibility(
                    visible = snackbarMessage != null,
                    enter = fadeIn(tween(220)) +
                        slideInVertically(spring(dampingRatio = 0.75f, stiffness = 420f)) { it } +
                        scaleIn(tween(260), initialScale = 0.94f),
                    exit = fadeOut(tween(180)) +
                        slideOutVertically(tween(220)) { it } +
                        scaleOut(tween(200), targetScale = 0.94f),
                    label = "snackbar",
                    modifier = Modifier.align(Alignment.BottomCenter),
                ) {
                    Snackbar(
                        modifier = Modifier
                            .navigationBarsPadding()
                            .padding(
                                bottom = if (showRail) 24.dp else 94.dp,
                                start = 20.dp,
                                end = if (showRail) 112.dp else 20.dp,
                            ),
                        action = {
                            BounceTextButton(onClick = { snackbarMessage = null }) { Text("知道了") }
                        },
                    ) { Text(lastSnackbar) }
                }

                AnimatedVisibility(
                    visible = showWebPreview && unlocked,
                    enter = fadeIn(tween(220)) +
                        scaleIn(spring(dampingRatio = 0.78f, stiffness = 380f), initialScale = 0.9f) +
                        slideInVertically(tween(300)) { it / 18 },
                    exit = fadeOut(tween(180)) +
                        scaleOut(tween(220), targetScale = 0.92f) +
                        slideOutVertically(tween(220)) { it / 24 },
                    label = "web_preview_window",
                ) {
                    WebPreviewDialog(
                        adminTokenProvider = { client.ensureAdminToken() },
                        siteUserJsonProvider = { client.siteUserJsonForPreview() },
                        hasSiteUser = siteUserName.isNotBlank(),
                    ) { showWebPreview = false }
                }

                if (!unlocked) {
                    // 指纹锁屏：盖住全部内容，验证通过才放行
                    var autoPrompted by remember { mutableStateOf(false) }
                    LaunchedEffect(launching) {
                        if (!launching && !autoPrompted) {
                            autoPrompted = true
                            tryUnlock()
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                            // 吃掉全部触摸：只画背景不拦截点击时，锁屏空白处
                            // 的点按会穿透到下面 Dock/卡片，锁了还能操作
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {},
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(32.dp),
                        ) {
                            Icon(
                                Icons.Filled.Fingerprint,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(64.dp),
                            )
                            Spacer(Modifier.height(16.dp))
                            Text(
                                "后台已锁定",
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "验证指纹或锁屏密码进入",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(24.dp))
                            Button(
                                onClick = { tryUnlock() },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                            ) {
                                Text("指纹解锁", fontWeight = FontWeight.SemiBold)
                            }
                            Spacer(Modifier.height(16.dp))
                            // 逃生口：生物识别真不可用时清会话+关锁回登录页，
                            // 不暴露任何已登录数据（会话一并清掉，需重新登录）
                            BounceTextButton(onClick = {
                                performLogout("已退出登录，请重新登录")
                                prefs.biometricLockEnabled = false
                                biometricEnabled = false
                                unlocked = true
                            }) {
                                Text(
                                    "无法验证？退出登录并关闭指纹锁",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                if (launching) {
                    LaunchOverlay { launching = false }
                }
            }
        }
    }
}

/**
 * 头部右上角实时时间：HH:mm 显示，对齐到下一分钟整点刷新，
 * 不用每秒轮询。平板（EXPANDED）字号大一号。
 */
@Composable
private fun HeaderClock(expanded: Boolean) {
    var timeText by remember {
        mutableStateOf(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date()))
    }
    LaunchedEffect(Unit) {
        val format = SimpleDateFormat("HH:mm", Locale.getDefault())
        while (true) {
            timeText = format.format(Date())
            // 睡到下一分钟整点再刷新，避免分钟中途跳变或漂移
            val now = System.currentTimeMillis()
            delay(60_000L - (now % 60_000L) + 50L)
        }
    }
    Text(
        text = timeText,
        fontSize = if (expanded) 28.sp else 20.sp,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onBackground,
    )
}
