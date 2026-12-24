package ci.kz.kotiya.admin.ui.components

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.http.SslError
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.util.Log
import android.webkit.ConsoleMessage
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.SslErrorHandler
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONObject
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlin.math.min
import kotlin.math.roundToInt

private const val PREVIEW_HOST = "kotiya.kz.ci"

/** 网页 JS 弹窗请求（alert/confirm/prompt）：结果只回一次，重复点/关窗竞态不双回。 */
private class JsDialogRequest(
    val kind: Kind,
    val message: String,
    val defaultValue: String,
    private val onConfirm: (String?) -> Unit,
    private val onCancel: () -> Unit,
) {
    enum class Kind { ALERT, CONFIRM, PROMPT }

    private val answered = AtomicBoolean(false)

    fun confirm(value: String? = null) {
        if (answered.compareAndSet(false, true)) onConfirm(value)
    }

    fun cancel() {
        if (answered.compareAndSet(false, true)) onCancel()
    }
}

/** 预览地址：跳过开屏视频并直达网页后台，cb 防缓存旧页。 */
private fun previewUrl(): String =
    "https://$PREVIEW_HOST/?admin-preview=1&preview=1&cb=${System.currentTimeMillis()}#/admin"

/**
 * 可自由拖动、右下角拖缩放的网页预览浮窗（用户明确要求的预览弹窗，内嵌 WebView）。
 * 无遮罩：浮窗外区域仍可操作后台界面；返回键或关闭按钮关闭。
 * 管理者自动登录：页面加载完成后把 App 当前 access token 写入网页
 * localStorage 的 kotiya-admin-token（网页端存裸 token、先读 localStorage），
 * 再触发网页 loadAdmin()，打开即管理员登录状态。仅对本站域名注入：
 * 注入前复查当前 host、拦截跳往外部站点的主框架导航、页面开始加载
 * 与关窗时取消待注入任务，JS 本身也带 hostname 守卫，避免站内跳转
 * 到外部站点时泄露 token；关窗/销毁前清掉本站 localStorage 里的 token。
 * 标题栏双击最大化/还原；返回键先退网页历史、到顶才关窗；站外主框架
 * 跳转拦截并提示；文件选择与 https 下载走系统组件。JS alert/confirm/prompt
 * 用原生对话框承接，target=_blank/window.open 的本站链接在当前浮窗打开，
 * 网页 console 日志透传到 logcat，错误/学习模块日志同时在浮窗底部提示。
 * 普通账号自动登录：若设置页填了普通账号，[siteUserJsonProvider] 返回
 * 网页 kotiya-user 格式 JSON，一并注入并触发网页用户/个人页重渲染。
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebPreviewDialog(
    adminTokenProvider: suspend () -> String?,
    siteUserJsonProvider: suspend () -> String? = { null },
    hasSiteUser: Boolean = false,
    onDismiss: () -> Unit,
) {
    val density = LocalDensity.current
    var progress by remember { mutableIntStateOf(0) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var dragging by remember { mutableStateOf(false) }
    var resizing by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    val scope = rememberCoroutineScope()
    // AndroidView factory 只执行一次，闭包里读的入参要用最新值桥接，
    // 否则浮窗开着时在设置里改了普通账号，刷新预览仍按旧状态注入
    val hasSiteUserState by rememberUpdatedState(hasSiteUser)
    val adminTokenProviderState by rememberUpdatedState(adminTokenProvider)
    val siteUserJsonProviderState by rememberUpdatedState(siteUserJsonProvider)
    var blockedNotice by remember { mutableStateOf<String?>(null) }
    // 网页 JS 弹窗（alert/confirm/prompt）：无 onJs* 时 confirm() 在 WebView
    // 里直接返回 false，删学习模块/删开屏视频等操作点了像没反应。
    var jsDialog by remember { mutableStateOf<JsDialogRequest?>(null) }
    fun showJsDialog(request: JsDialogRequest) {
        // 上一个还没答就又来一个：先取消旧的，免得网页 JS 永久挂起
        jsDialog?.cancel()
        jsDialog = request
    }
    fun cancelJsDialog() {
        jsDialog?.cancel()
        jsDialog = null
    }
    // 网页文件选择（网盘上传/换头像）：无 onShowFileChooser 时点上传毫无反应
    var fileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    val singleFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri ->
        fileCallback?.onReceiveValue(uri?.let { arrayOf(it) })
        fileCallback = null
    }
    val multiFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        fileCallback?.onReceiveValue(
            if (uris.isEmpty()) null else uris.toTypedArray(),
        )
        fileCallback = null
    }
    fun cancelFileChooser() {
        fileCallback?.onReceiveValue(null)
        fileCallback = null
    }
    LaunchedEffect(blockedNotice) {
        if (blockedNotice != null) {
            delay(2600)
            blockedNotice = null
        }
    }
    // 待注入任务与关闭标记：跳转/关窗时取消，避免迟到的注入落到外部页面
    val injectionJobs = remember { mutableListOf<Job>() }
    val previewClosed = remember { AtomicBoolean(false) }

    // 注入代次：每次取消/新页面自增，迟到的旧任务即使 provider 不响应
    // 取消（网络请求中），返回后也会因代次对不上被丢弃，不会把旧 token
    // 覆盖到新页面上。
    var injectionGeneration by remember { mutableIntStateOf(0) }

    fun cancelInjections() {
        injectionGeneration++
        injectionJobs.forEach { it.cancel() }
        injectionJobs.clear()
    }

    /** 本站判定必须带 https：只查 host 会把 http 降级页也当本站注入 token。 */
    fun isSiteUrl(url: String?): Boolean {
        val uri = url?.let { runCatching { Uri.parse(it) }.getOrNull() } ?: return false
        val portOk = uri.port == -1 || uri.port == 443
        return uri.scheme.equals("https", ignoreCase = true) && uri.host == PREVIEW_HOST && portOk
    }

    /** 注入前最后一道复查：未关窗、代次未变且当前页面仍是本站 https。 */
    fun canInject(view: WebView, generation: Int): Boolean =
        !previewClosed.get() && generation == injectionGeneration && isSiteUrl(view.url)

    /**
     * 只用 JS 清掉本站 localStorage 里的管理员/普通账号两个 token。
     * 绝不能用 WebStorage.deleteOrigin 按源清存储：它清的是 IndexedDB/
     * OPFS/WebSQL，学习区牌组与复习数据就存在 IndexedDB 里，每次开关
     * 浮窗都会把在预览里下载/同步的学习数据清掉，删除未完成时学习区
     * 初始化还会卡住（表现为学习区下载不出来）。它也不清 localStorage，
     * 对清 token 本来就没用。当前页不是本站/JS 没跑成时旧 token 可能
     * 残留，下次打开会在 onPageFinished 被新注入覆盖，风险可控；
     * 学习模块的 Cache Storage 同理保留，下载一次后关窗重开仍在。
     */
    fun clearInjectedTokens(view: WebView?) {
        if (view != null && isSiteUrl(view.url)) {
            runCatching {
                view.evaluateJavascript(
                    "try{if(location.protocol==='https:'&&location.hostname==='$PREVIEW_HOST'){" +
                        "localStorage.removeItem('kotiya-admin-token');" +
                        "localStorage.removeItem('kotiya-user')}}catch(e){}",
                    null,
                )
            }
        }
    }

    fun dismissPreview() {
        previewClosed.set(true)
        cancelInjections()
        cancelFileChooser()
        cancelJsDialog()
        webViewRef?.let { view ->
            clearInjectedTokens(view)
            runCatching { view.stopLoading() }
        }
        onDismiss()
    }

    DisposableEffect(Unit) {
        onDispose {
            previewClosed.set(true)
            cancelInjections()
            cancelFileChooser()
            cancelJsDialog()
            // 组合销毁（锁定/退出/切页）也清 token，不只靠关闭按钮路径
            clearInjectedTokens(webViewRef)
        }
    }

    // 返回键先退网页历史（站内 hash 导航），退无可退才关浮窗
    BackHandler {
        val view = webViewRef
        if (view != null && view.canGoBack()) view.goBack() else dismissPreview()
    }

    // 打开浮窗就预热普通账号 token（与网页加载并行），页面完成时可立即注入，
    // 不再等 onPageFinished 后才开始异步换 token、用户先看到未登录界面。
    LaunchedEffect(Unit) {
        if (hasSiteUser) {
            try {
                siteUserJsonProviderState()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // 预热失败不提示，页面完成注入时会再试
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val maxWPx = constraints.maxWidth.toFloat()
        val maxHPx = constraints.maxHeight.toFloat()
        val minWPx = with(density) { 300.dp.toPx() }
        val minHPx = with(density) { 360.dp.toPx() }

        // 初始尺寸/位置：居中，平板约 760×640dp，手机占屏宽 92%
        var winW by remember {
            mutableFloatStateOf(min(maxWPx * 0.92f, with(density) { 760.dp.toPx() }))
        }
        var winH by remember {
            mutableFloatStateOf(min(maxHPx * 0.78f, with(density) { 640.dp.toPx() }))
        }
        var offsetX by remember { mutableFloatStateOf((maxWPx - winW) / 2f) }
        var offsetY by remember { mutableFloatStateOf((maxHPx - winH) / 2f) }

        // 期望尺寸/位置与实际显示分离：键盘弹出（adjustResize 缩小可用高）、
        // 旋转到横屏时只夹显示值，不改期望值；键盘收起/转回竖屏自动恢复，
        // 不再出现打一次字浮窗就永久变矮、横屏回来也回不去。
        val effW = winW.coerceIn(min(minWPx, maxWPx), maxWPx)
        val effH = winH.coerceIn(min(minHPx, maxHPx), maxHPx)
        val effX = offsetX.coerceIn(0f, (maxWPx - effW).coerceAtLeast(0f))
        val effY = offsetY.coerceIn(0f, (maxHPx - effH).coerceAtLeast(0f))
        // 手势闭包读最新边界又不因尺寸变化重启手势（重启会打断拖动、
        // dragging 标志可能卡住）：用 rememberUpdatedState 桥接。
        val maxWState by rememberUpdatedState(maxWPx)
        val maxHState by rememberUpdatedState(maxHPx)
        val effWState by rememberUpdatedState(effW)
        val effHState by rememberUpdatedState(effH)
        val effXState by rememberUpdatedState(effX)
        val effYState by rememberUpdatedState(effY)
        val minWState by rememberUpdatedState(minWPx)
        val minHState by rememberUpdatedState(minHPx)
        // 双击标题栏最大化/还原
        var maximized by remember { mutableStateOf(false) }
        var savedBounds by remember { mutableStateOf<FloatArray?>(null) }
        fun toggleMaximize() {
            if (maximized) {
                savedBounds?.let { b ->
                    winW = b[0]; winH = b[1]; offsetX = b[2]; offsetY = b[3]
                }
                maximized = false
            } else {
                savedBounds = floatArrayOf(effW, effH, effX, effY)
                winW = maxWPx; winH = maxHPx; offsetX = 0f; offsetY = 0f
                maximized = true
            }
        }
        // pointerInput(Unit) 只建一次手势，闭包须读最新 toggle（边界值会变）
        val toggleMaximizeState by rememberUpdatedState { toggleMaximize() }

        // 拖动/缩放中：阴影加深 + 轻微放大，松手弹簧落回
        val lifted = dragging || resizing
        val shadowElevation by animateDpAsState(
            targetValue = if (lifted) 44.dp else 24.dp,
            animationSpec = tween(200),
            label = "web_preview_shadow",
        )
        val windowScale by animateFloatAsState(
            targetValue = if (lifted) 1.012f else 1f,
            animationSpec = spring(dampingRatio = 0.7f, stiffness = 420f),
            label = "web_preview_scale",
        )
        val shape = RoundedCornerShape(24.dp)
        val surface = MaterialTheme.colorScheme.surface
        val outline = MaterialTheme.colorScheme.outlineVariant

        Box(
            modifier = Modifier
                .offset { IntOffset(effX.roundToInt(), effY.roundToInt()) }
                .size(with(density) { effW.toDp() }, with(density) { effH.toDp() })
                .graphicsLayer { scaleX = windowScale; scaleY = windowScale }
                .shadow(shadowElevation, shape)
                .clip(shape)
                .background(surface.copy(alpha = 0.97f))
                .border(1.dp, outline.copy(alpha = 0.6f), shape),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // 标题栏：空白区拖动移动浮窗
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .padding(start = 16.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                detectTapGestures(onDoubleTap = { toggleMaximizeState() })
                            }
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = {
                                        dragging = true
                                        // 起拖时把期望位置对齐显示位置（键盘/横屏夹过时防跳位），
                                        // 之后用状态本身累加，不怕事件快于重组丢位移
                                        offsetX = effXState
                                        offsetY = effYState
                                    },
                                    onDragEnd = { dragging = false },
                                    onDragCancel = { dragging = false },
                                ) { change, dragAmount ->
                                    change.consume()
                                    maximized = false
                                    offsetX = (offsetX + dragAmount.x)
                                        .coerceIn(0f, (maxWState - effWState).coerceAtLeast(0f))
                                    offsetY = (offsetY + dragAmount.y)
                                        .coerceIn(0f, (maxHState - effHState).coerceAtLeast(0f))
                                }
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Filled.DragHandle,
                            contentDescription = "拖动移动",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                "在线预览网页",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "kotiya.kz.ci",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                    BounceIconButton(onClick = {
                        loadError = null
                        webViewRef?.reload()
                    }) {
                        Icon(Icons.Filled.Refresh, contentDescription = "刷新")
                    }
                    BounceIconButton(onClick = { dismissPreview() }) {
                        Icon(Icons.Filled.Close, contentDescription = "关闭")
                    }
                }

                if (progress in 1..99) {
                    val animatedProgress by animateFloatAsState(
                        targetValue = progress / 100f,
                        animationSpec = tween(250),
                        label = "web_preview_progress",
                    )
                    LinearProgressIndicator(
                        progress = { animatedProgress },
                        modifier = Modifier.fillMaxWidth().height(4.dp),
                    )
                } else {
                    Spacer(Modifier.height(4.dp))
                }

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { context ->
                            WebView(context).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.loadWithOverviewMode = true
                                settings.useWideViewPort = true
                                settings.setSupportZoom(true)
                                settings.builtInZoomControls = true
                                settings.displayZoomControls = false
                                // 预览只看本站 https：关本地文件/content 访问与混合内容
                                settings.allowFileAccess = false
                                settings.allowContentAccess = false
                                settings.mixedContentMode =
                                    WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                settings.safeBrowsingEnabled = true
                                // 开屏视频等媒体免手势自动播（默认 true 时浮窗里播不了）
                                settings.mediaPlaybackRequiresUserGesture = false
                                // target="_blank"/window.open：开多窗口承接，
                                // onCreateWindow 里把本站链接转回当前浮窗打开
                                settings.setSupportMultipleWindows(true)
                                settings.javaScriptCanOpenWindowsAutomatically = true
                                // 下载链接（网盘文件等）：https 交系统浏览器，
                                // blob:/data: 等无法外开的明确提示，不再点了没反应
                                setDownloadListener { url, _, _, _, _ ->
                                    if (url.startsWith("https://", ignoreCase = true)) {
                                        runCatching {
                                            context.startActivity(
                                                Intent(Intent.ACTION_VIEW, Uri.parse(url)),
                                            )
                                        }.onFailure { blockedNotice = "无法打开下载链接" }
                                    } else {
                                        blockedNotice = "此下载无法在预览窗内打开"
                                    }
                                }
                                webViewClient = object : WebViewClient() {
                                    override fun onPageFinished(view: WebView, url: String?) {
                                        super.onPageFinished(view, url)
                                        // 仅本站注入管理员 token；每次加载完成都写最新 token
                                        // （App 自动续期后 prefs 里是新 token），刷新也保持登录
                                        if (isSiteUrl(url) && !previewClosed.get()) {
                                            // 新一轮注入前作废上一轮：多次 onPageFinished
                                            // 时旧任务迟到返回不会覆盖新 token
                                            cancelInjections()
                                            val generation = injectionGeneration
                                            // 管理员与普通账号分开注入：普通账号异步换 token
                                            // 慢/失败不再拖住管理员登录（此前同属一个协程串行）。
                                            injectionJobs += scope.launch {
                                                val token = try {
                                                    adminTokenProviderState()
                                                } catch (e: CancellationException) {
                                                    throw e
                                                } catch (e: Exception) {
                                                    null
                                                }?.takeIf { it.isNotBlank() }
                                                // 异步换 token 期间可能已跳转/关窗：注入前复查
                                                if (token != null && canInject(view, generation)) {
                                                    val js = "if(location.protocol==='https:'&&location.hostname==='$PREVIEW_HOST'){" +
                                                        "try{localStorage.setItem('kotiya-admin-token'," +
                                                        JSONObject.quote(token) + ")}catch(e){}" +
                                                        "try{if(location.hash.indexOf('/admin')>-1&&" +
                                                        "typeof loadAdmin==='function')loadAdmin()}catch(e){}}"
                                                    runCatching { view.evaluateJavascript(js, null) }
                                                }
                                            }
                                            injectionJobs += scope.launch {
                                                val userJson = if (hasSiteUserState) {
                                                    try {
                                                        siteUserJsonProviderState()
                                                    } catch (e: CancellationException) {
                                                        throw e
                                                    } catch (e: Exception) {
                                                        null
                                                    }?.takeIf { it.isNotBlank() }
                                                } else {
                                                    null
                                                }
                                                // 未配置普通账号时清掉旧注入，避免清除后预览仍是旧账号；
                                                // 已配置但换 token 失败则不动现有登录态。
                                                if (userJson == null && hasSiteUserState) return@launch
                                                val js = if (userJson == null) {
                                                    "try{localStorage.removeItem('kotiya-user')}catch(e){}"
                                                } else {
                                                    // 每步独立 try：某步渲染抛错不连累登录态写入与后续刷新；
                                                    // 同步网页登录成功时的菜单/按钮/头像更新。
                                                    "try{localStorage.setItem('kotiya-user'," +
                                                        JSONObject.quote(userJson) + ")}catch(e){}" +
                                                        "try{if(window.__kotiyaRenderUser)__kotiyaRenderUser()}catch(e){}" +
                                                        "try{if(window.__kotiyaRenderProfile)__kotiyaRenderProfile()}catch(e){}" +
                                                        "try{var _u=JSON.parse(localStorage.getItem('kotiya-user')||'{}');" +
                                                        "var _ma=document.getElementById('menuAuth');" +
                                                        "if(_ma&&_u.name){_ma.innerHTML='<span class=\"menu-index\">08</span>个人页面';" +
                                                        "_ma.onclick=function(){var o=document.getElementById('menuOverlay');" +
                                                        "if(o)o.classList.remove('open');location.hash='#/profile'}}" +
                                                        "var _ab=document.getElementById('authNavBtn');if(_ab)_ab.style.display='none';" +
                                                        "if(_u.name&&window.__kotiyaSyncAvatar)__kotiyaSyncAvatar(_u.name)}catch(e){}"
                                                }
                                                // 注入与重注入前都复查当前 host，JS 再带 hostname 守卫
                                                val guardedJs =
                                                    "if(location.protocol==='https:'&&location.hostname==='$PREVIEW_HOST'){$js}"
                                                if (canInject(view, generation)) {
                                                    runCatching {
                                                        view.evaluateJavascript(guardedJs, null)
                                                    }
                                                }
                                                // 迟到脚本/二次渲染可能覆盖，900ms 后幂等重注入一次
                                                delay(900)
                                                if (canInject(view, generation)) {
                                                    runCatching {
                                                        view.evaluateJavascript(guardedJs, null)
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    override fun onPageStarted(
                                        view: WebView,
                                        url: String?,
                                        favicon: Bitmap?,
                                    ) {
                                        super.onPageStarted(view, url, favicon)
                                        // 新页面开始加载：上一页的待注入任务作废，
                                        // 防止迟到注入落到新页面（尤其外部站点）
                                        cancelInjections()
                                        progress = 0
                                        loadError = null
                                    }

                                    override fun shouldOverrideUrlLoading(
                                        view: WebView,
                                        request: WebResourceRequest,
                                    ): Boolean {
                                        // 主框架跳往外部站点直接拦截：预览只看本站，
                                        // 也杜绝 token 被带到外部页面；about:blank 放行（关窗清理用）
                                        if (request.isForMainFrame) {
                                            val target = request.url?.toString()
                                            if (target != "about:blank" && !isSiteUrl(target)) {
                                                cancelInjections()
                                                // 不再静默吞掉：告诉用户为什么点了没反应
                                                blockedNotice =
                                                    "已拦截站外链接，预览窗只打开本站"
                                                return true
                                            }
                                        }
                                        return false // 站内跳转留在预览窗内
                                    }

                                    override fun onReceivedError(
                                        view: WebView,
                                        request: WebResourceRequest,
                                        error: WebResourceError,
                                    ) {
                                        val desc = error.description?.toString().orEmpty()
                                        if (request.isForMainFrame &&
                                            !desc.contains("ERR_ABORTED", ignoreCase = true)
                                        ) {
                                            loadError = "网页加载失败，检查网络后重试"
                                        }
                                    }

                                    override fun onReceivedHttpError(
                                        view: WebView,
                                        request: WebResourceRequest,
                                        errorResponse: WebResourceResponse,
                                    ) {
                                        if (request.isForMainFrame &&
                                            errorResponse.statusCode >= 400
                                        ) {
                                            loadError =
                                                "网页返回 ${errorResponse.statusCode}，稍后重试"
                                        }
                                    }

                                    override fun onReceivedSslError(
                                        view: WebView,
                                        handler: SslErrorHandler,
                                        error: SslError,
                                    ) {
                                        handler.cancel()
                                        loadError = "证书校验失败，已停止加载"
                                    }
                                }
                                webChromeClient = object : WebChromeClient() {
                                    override fun onProgressChanged(view: WebView, newProgress: Int) {
                                        progress = newProgress
                                    }

                                    override fun onConsoleMessage(
                                        consoleMessage: ConsoleMessage,
                                    ): Boolean {
                                        val text = consoleMessage.message().orEmpty()
                                        if (ci.kz.kotiya.admin.BuildConfig.DEBUG) {
                                            val where = "${consoleMessage.sourceId()}" +
                                                ":${consoleMessage.lineNumber()}"
                                            when (consoleMessage.messageLevel()) {
                                                ConsoleMessage.MessageLevel.ERROR ->
                                                    Log.e("KotiyaWebPreview", "$where $text")
                                                ConsoleMessage.MessageLevel.WARNING ->
                                                    Log.w("KotiyaWebPreview", "$where $text")
                                                else ->
                                                    Log.d("KotiyaWebPreview", "$where $text")
                                            }
                                        }
                                        if (blockedNotice == null && (
                                                consoleMessage.messageLevel() ==
                                                    ConsoleMessage.MessageLevel.ERROR ||
                                                    text.contains("[study-module]")
                                                )
                                        ) {
                                            blockedNotice = text.take(120)
                                        }
                                        return true
                                    }

                                    override fun onJsAlert(
                                        view: WebView,
                                        url: String?,
                                        message: String?,
                                        result: JsResult,
                                    ): Boolean {
                                        showJsDialog(
                                            JsDialogRequest(
                                                JsDialogRequest.Kind.ALERT,
                                                message.orEmpty(),
                                                "",
                                                onConfirm = { result.confirm() },
                                                onCancel = { result.cancel() },
                                            ),
                                        )
                                        return true
                                    }

                                    override fun onJsConfirm(
                                        view: WebView,
                                        url: String?,
                                        message: String?,
                                        result: JsResult,
                                    ): Boolean {
                                        showJsDialog(
                                            JsDialogRequest(
                                                JsDialogRequest.Kind.CONFIRM,
                                                message.orEmpty(),
                                                "",
                                                onConfirm = { result.confirm() },
                                                onCancel = { result.cancel() },
                                            ),
                                        )
                                        return true
                                    }

                                    override fun onJsPrompt(
                                        view: WebView,
                                        url: String?,
                                        message: String?,
                                        defaultValue: String?,
                                        result: JsPromptResult,
                                    ): Boolean {
                                        showJsDialog(
                                            JsDialogRequest(
                                                JsDialogRequest.Kind.PROMPT,
                                                message.orEmpty(),
                                                defaultValue.orEmpty(),
                                                onConfirm = { result.confirm(it.orEmpty()) },
                                                onCancel = { result.cancel() },
                                            ),
                                        )
                                        return true
                                    }

                                    override fun onCreateWindow(
                                        view: WebView,
                                        isDialog: Boolean,
                                        isUserGesture: Boolean,
                                        resultMsg: Message,
                                    ): Boolean {
                                        // 不真开第二个窗口：临时子 WebView 截获目标地址，
                                        // 本站链接在当前浮窗打开（保持登录注入与站外拦截），
                                        // 站外链接和主框架一样拦截提示，不带 token 外跳。
                                        val transport = resultMsg.obj
                                            as? WebView.WebViewTransport ?: return false
                                        val childDestroyed = AtomicBoolean(false)
                                        val child = WebView(view.context)
                                        val childHandler = Handler(Looper.getMainLooper())
                                        lateinit var timeoutDestroy: Runnable
                                        fun destroyChild() {
                                            childHandler.removeCallbacks(timeoutDestroy)
                                            if (childDestroyed.compareAndSet(false, true)) {
                                                runCatching { child.stopLoading() }
                                                runCatching { child.destroy() }
                                            }
                                        }
                                        timeoutDestroy = Runnable { destroyChild() }
                                        child.settings.javaScriptEnabled = true
                                        child.settings.allowFileAccess = false
                                        child.settings.allowContentAccess = false
                                        child.settings.mixedContentMode =
                                            WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                        child.webViewClient = object : WebViewClient() {
                                            override fun onReceivedSslError(
                                                childView: WebView,
                                                handler: SslErrorHandler,
                                                error: SslError,
                                            ) {
                                                handler.cancel()
                                                childHandler.post { destroyChild() }
                                            }

                                            override fun shouldOverrideUrlLoading(
                                                childView: WebView,
                                                request: WebResourceRequest,
                                            ): Boolean {
                                                val target = request.url?.toString()
                                                if (target != null && target != "about:blank") {
                                                    if (isSiteUrl(target) &&
                                                        !previewClosed.get()
                                                    ) {
                                                        view.loadUrl(target)
                                                    } else if (!previewClosed.get()) {
                                                        blockedNotice = "已拦截站外链接"
                                                    }
                                                    childHandler.post { destroyChild() }
                                                }
                                                return true
                                            }
                                        }
                                        childHandler.postDelayed(timeoutDestroy, 5000)
                                        transport.webView = child
                                        resultMsg.sendToTarget()
                                        return true
                                    }

                                    override fun onShowFileChooser(
                                        view: WebView,
                                        filePathCallback: ValueCallback<Array<Uri>>,
                                        fileChooserParams: WebChromeClient.FileChooserParams,
                                    ): Boolean {
                                        // 上一个选择还没回调就又点：先取消旧的防网页卡死
                                        cancelFileChooser()
                                        fileCallback = filePathCallback
                                        val accept = fileChooserParams.acceptTypes
                                            ?.filter { it.isNotBlank() }
                                            .orEmpty()
                                        return try {
                                            if (fileChooserParams.mode ==
                                                WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE
                                            ) {
                                                multiFileLauncher.launch(
                                                    if (accept.isEmpty()) {
                                                        arrayOf("*/*")
                                                    } else {
                                                        accept.toTypedArray()
                                                    },
                                                )
                                            } else {
                                                singleFileLauncher.launch(
                                                    accept.singleOrNull() ?: "*/*",
                                                )
                                            }
                                            true
                                        } catch (e: Exception) {
                                            cancelFileChooser()
                                            blockedNotice = "无法打开文件选择器"
                                            false
                                        }
                                    }
                                }
                                // 加载前不清存储：deleteOrigin 会连学习区 IndexedDB
                                // 一起清（见 clearInjectedTokens 注释）。残留旧 token
                                // 先渲染一瞬，onPageFinished 注入最新 token 后即纠正。
                                loadUrl(previewUrl())
                                webViewRef = this
                            }
                        },
                        onRelease = { view ->
                            previewClosed.set(true)
                            cancelInjections()
                            cancelFileChooser()
                            cancelJsDialog()
                            runCatching { view.stopLoading() }
                            // 先清本站 localStorage 里的 token 再销毁：
                            // 等 JS 回调或 300ms 超时，二者先到为准，只销毁一次
                            var destroyed = false
                            val releaseHandler = Handler(Looper.getMainLooper())
                            lateinit var fallbackDestroy: Runnable
                            fun destroyOnce() {
                                releaseHandler.removeCallbacks(fallbackDestroy)
                                if (!destroyed) {
                                    destroyed = true
                                    runCatching { view.destroy() }
                                }
                            }
                            fallbackDestroy = Runnable { destroyOnce() }
                            if (isSiteUrl(view.url)) {
                                runCatching {
                                    view.evaluateJavascript(
                                        "try{if(location.protocol==='https:'&&location.hostname==='$PREVIEW_HOST'){" +
                                            "localStorage.removeItem('kotiya-admin-token');" +
                                            "localStorage.removeItem('kotiya-user')}}catch(e){}",
                                    ) { destroyOnce() }
                                }
                                releaseHandler.postDelayed(fallbackDestroy, 300)
                            } else {
                                destroyOnce()
                            }
                        },
                    )

                    loadError?.let { message ->
                        Column(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.surface)
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                        ) {
                            Text(message, fontSize = 14.sp)
                            BounceTextButton(onClick = {
                                loadError = null
                                webViewRef?.reload()
                            }) { Text("重试") }
                        }
                    }
                }
            }

            // 网页 JS 弹窗：alert 只有确认，confirm 确认/取消，prompt 带输入框。
            // 点外部/返回键按取消处理（alert 按确认，JS 侧无区别且不挂起）。
            jsDialog?.let { request ->
                var promptText by remember(request) {
                    mutableStateOf(request.defaultValue)
                }
                AlertDialog(
                    onDismissRequest = {
                        if (request.kind == JsDialogRequest.Kind.ALERT) {
                            request.confirm()
                        } else {
                            request.cancel()
                        }
                        if (jsDialog === request) jsDialog = null
                    },
                    title = { Text("kotiya.kz.ci") },
                    text = {
                        Column {
                            Text(request.message)
                            if (request.kind == JsDialogRequest.Kind.PROMPT) {
                                Spacer(Modifier.height(12.dp))
                                OutlinedTextField(
                                    value = promptText,
                                    onValueChange = { promptText = it },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    },
                    confirmButton = {
                        BounceTextButton(onClick = {
                            request.confirm(
                                if (request.kind == JsDialogRequest.Kind.PROMPT) {
                                    promptText
                                } else {
                                    null
                                },
                            )
                            if (jsDialog === request) jsDialog = null
                        }) { Text("确定") }
                    },
                    dismissButton = {
                        if (request.kind != JsDialogRequest.Kind.ALERT) {
                            BounceTextButton(onClick = {
                                request.cancel()
                                if (jsDialog === request) jsDialog = null
                            }) { Text("取消") }
                        }
                    },
                )
            }

            // 站外拦截/下载提示：浮窗内底部小条，自动消失
            blockedNotice?.let { notice ->
                Text(
                    notice,
                    fontSize = 12.sp,
                    // inverseSurface 底必须配 inverseOnSurface：配 onSurface
                    // 深浅色下都与底同色，提示条文字看不见
                    color = MaterialTheme.colorScheme.inverseOnSurface,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 18.dp, start = 48.dp, end = 48.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.92f))
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // 右下角缩放把手
            val handleColor = MaterialTheme.colorScheme.onSurfaceVariant
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(48.dp)
                    .semantics { contentDescription = "拖动缩放浮窗" }
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = {
                                resizing = true
                                winW = effWState
                                winH = effHState
                                offsetX = effXState
                                offsetY = effYState
                            },
                            onDragEnd = { resizing = false },
                            onDragCancel = { resizing = false },
                        ) { change, dragAmount ->
                            change.consume()
                            maximized = false
                            // 上限不能超过屏幕剩余空间：旧写法 coerceAtLeast(min)
                            // 在横屏/小屏会把窗口撑出屏幕、把手拖不回来。
                            val lowerW = min(minWState, maxWState)
                            val upperW = min(maxWState - effXState, maxWState)
                                .coerceAtLeast(lowerW)
                            val lowerH = min(minHState, maxHState)
                            val upperH = min(maxHState - effYState, maxHState)
                                .coerceAtLeast(lowerH)
                            winW = (winW + dragAmount.x).coerceIn(lowerW, upperW)
                            winH = (winH + dragAmount.y).coerceIn(lowerH, upperH)
                        }
                    },
                contentAlignment = Alignment.BottomEnd,
            ) {
                Canvas(modifier = Modifier.size(22.dp).padding(end = 6.dp, bottom = 6.dp)) {
                    val stroke = 2.dp.toPx()
                    // 三条斜线表示可拖缩放
                    for (i in 0..2) {
                        val inset = i * size.minDimension / 3f
                        drawLine(
                            color = handleColor,
                            start = Offset(inset, size.height),
                            end = Offset(size.width, inset),
                            strokeWidth = stroke,
                        )
                    }
                }
            }
        }
    }
}
