package ci.kz.kotiya.admin.data

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64 as AndroidBase64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.Reader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.KeyStore
import java.util.Base64
import java.util.concurrent.atomic.AtomicLong
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * runCatching 的协程安全版：CancellationException 必须重抛，否则协程取消
 * 会被当成普通失败吞掉（已取消的请求还回错误结果、甚至继续写回会话）。
 * 其余 Throwable 与 runCatching 一致，收进 Result.failure。
 */
private inline fun <T> runCatchingRethrowCancellation(block: () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        Result.failure(e)
    }

/** 单次接口响应字符上限（留言 200 条/文件 100 个的正常响应远小于此）。 */
private const val MAX_RESPONSE_CHARS = 8 * 1024 * 1024

/**
 * 限量读文本：循环读满 limit 或 EOF（单次 read 可能只回一小块）。
 * truncate=false 时超限抛 IOException（截断的 JSON 解析必失败，
 * 不如明确报响应过大）；truncate=true 时只取前 limit 字符。
 */
private fun readTextLimited(reader: Reader, limit: Int, truncate: Boolean = false): String {
    val builder = StringBuilder()
    val buffer = CharArray(8192)
    while (true) {
        val read = reader.read(buffer)
        if (read < 0) break
        if (builder.length + read > limit) {
            if (!truncate) throw IOException("响应过大，已中止读取")
            builder.append(buffer, 0, limit - builder.length)
            break
        }
        builder.append(buffer, 0, read)
    }
    return builder.toString()
}

/**
 * 本机偏好。敏感项（access/refresh token、普通账号密码与登录态 JSON）用
 * Android Keystore 里的 AES-256-GCM 密钥加密后才落盘（平台 API 自实现，
 * 无新增依赖）；密钥不出 Keystore，备份/导出 prefs 也解不开。
 * 旧版本明文数据首次读取时自动改写为密文（无感迁移）；密文解不开
 * （如密钥被系统清除）按未登录处理，要求重新登录，不崩溃。
 * 会话 generation：退出登录/会话失效时递增，在途的续期/登录写回前
 * 校验 generation 未变，防止退出后旧请求把会话写回来复活。
 * 会话/凭据等关键写用 commit 同步落盘（防进程被杀时 apply 异步刷盘丢失、
 * 旧会话复活）；主题/小组件快照等非关键写仍用 apply。
 */
class AdminPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("admin", Context.MODE_PRIVATE)
    private val cacheDir = File(context.filesDir, "admin-cache").apply { mkdirs() }

    private fun cacheFile(key: String): File = File(cacheDir, "$key.json")

    private fun readCache(key: String): String? {
        val file = cacheFile(key)
        if (file.isFile) {
            return runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
        }
        // 兼容迁移旧 SharedPreferences 缓存并清除旧大字段
        val legacy = prefs.getString(key, null) ?: return null
        writeCache(key, legacy)
        prefs.edit().remove(key).apply()
        return legacy
    }

    private fun writeCache(key: String, value: String?) {
        val file = cacheFile(key)
        if (value.isNullOrBlank()) {
            runCatching { file.delete() }
            return
        }
        runCatching {
            val tmp = File(cacheDir, "$key.tmp")
            tmp.writeText(value, Charsets.UTF_8)
            if (!tmp.renameTo(file)) {
                file.writeText(value, Charsets.UTF_8)
                tmp.delete()
            }
        }
    }

    /** 当前会话代次（进程内共享，多实例一致）。 */
    fun currentSessionGeneration(): Long = sessionGeneration.get()

    private fun readSecret(key: String): String? {
        val stored = prefs.getString(key, null)?.takeIf { it.isNotBlank() } ?: return null
        if (stored.startsWith(SECRET_PREFIX)) {
            return SecretCipher.decrypt(stored.removePrefix(SECRET_PREFIX))
                ?.takeIf { it.isNotBlank() }
        }
        // 旧版本明文：读出后立即改写为密文完成迁移；加密失败也不回写明文，
        // 本次仍返回明文值保证不掉登录，下次写入时再加密。
        SecretCipher.encrypt(stored)?.let { encrypted ->
            // 明文迁移改写同步落盘，防进程被杀后明文残留
            prefs.edit().putString(key, SECRET_PREFIX + encrypted).commit()
        }
        return stored
    }

    private fun SharedPreferences.Editor.putSecret(key: String, value: String?): Boolean {
        if (value.isNullOrBlank()) {
            remove(key)
            return true
        }
        val encrypted = SecretCipher.encrypt(value) ?: run {
            // 加密不可用时绝不降级明文落盘：清掉该项，按未登录/未填处理
            remove(key)
            return false
        }
        putString(key, SECRET_PREFIX + encrypted)
        return true
    }

    var token: String?
        get() = readSecret("token")
        set(value) {
            prefs.edit().apply { putSecret("token", value) }.commit()
        }

    var refreshToken: String?
        get() = readSecret("refresh_token")
        set(value) {
            prefs.edit().apply { putSecret("refresh_token", value) }.commit()
        }

    /** access token 过期时刻（epoch 秒），0 表示未知（旧版本登录的会话）。 */
    var expiresAt: Long
        get() = prefs.getLong("expires_at", 0L)
        set(value) {
            prefs.edit().putLong("expires_at", value).apply()
        }

    /**
     * 保存会话。expectedGeneration 非空时（续期/登录在途写回）先校验代次：
     * 期间已退出登录则拒绝写入并返回 false，会话不复活。
     * 加密失败同样返回 false，不落明文。
     */
    fun saveSession(
        accessToken: String,
        refreshToken: String?,
        expiresAt: Long,
        expectedGeneration: Long? = null,
    ): Boolean {
        if (expectedGeneration != null && expectedGeneration != sessionGeneration.get()) {
            return false
        }
        var ok = true
        // 会话关键写：commit 同步落盘，落盘失败也算保存失败（上层走重新登录），
        // 不留「内存里有、杀进程后没了/还是旧 token」的不一致
        val committed = prefs.edit().apply {
            if (!putSecret("token", accessToken)) ok = false
            if (!putSecret("refresh_token", refreshToken)) ok = false
            putLong("expires_at", expiresAt)
        }.commit()
        return ok && committed
    }

    var email: String
        get() = prefs.getString("email", "") ?: ""
        set(value) {
            prefs.edit().putString("email", value.trim()).apply()
        }

    var themeMode: ThemeMode
        get() = ThemeMode.fromKey(prefs.getString("theme_mode", ThemeMode.SYSTEM.key))
        set(value) {
            prefs.edit().putString("theme_mode", value.key).apply()
        }

    /**
     * 清会话并递增 generation：在途续期/登录/请求的结果之后写回会被
     * 代次校验拒绝。返回新代次，供界面层同步自己的会话代次。
     */
    fun clearSession(): Long {
        val next = sessionGeneration.incrementAndGet()
        clearPageCache()
        prefs.edit().remove("token").remove("refresh_token").remove("expires_at")
            .remove("cache_drive").remove("cache_anki").remove("cache_trash")
            .remove("cache_assets").remove("cache_accounts").remove("cache_users")
            .commit()
        return next
    }

    /** 普通账号（网页账号）名，仅存本机私有存储，供预览自动登录。 */
    var siteUserName: String
        get() = prefs.getString("site_user_name", "") ?: ""
        set(value) { prefs.edit().putString("site_user_name", value.trim()).apply() }

    /**
     * 普通账号密码：预览自动登录依赖它跨启动复用，故加密落盘（Keystore
     * AES-GCM，见类注释）；不写进代码/不上传。解不开按未填处理，需重填。
     */
    var siteUserPassword: String
        get() = readSecret("site_user_password") ?: ""
        set(value) {
            prefs.edit().apply { putSecret("site_user_password", value) }.commit()
        }

    /** 已换取的普通账号登录态 JSON（网页 kotiya-user 格式，内含 token，加密落盘）。 */
    var siteUserJson: String?
        get() = readSecret("site_user_json")
        set(value) {
            prefs.edit().apply { putSecret("site_user_json", value) }.commit()
        }

    var siteUserExpiresAt: Long
        get() = prefs.getLong("site_user_expires_at", 0L)
        set(value) { prefs.edit().putLong("site_user_expires_at", value).apply() }

    /** 指纹锁开关，默认关；设置里开启时先验证一次指纹/设备凭据。 */
    var biometricLockEnabled: Boolean
        get() = prefs.getBoolean("biometric_lock", false)
        set(value) { prefs.edit().putBoolean("biometric_lock", value).commit() }

    /** 新留言通知开关，默认关；开启时申请通知权限。 */
    var notifyNewMessages: Boolean
        get() = prefs.getBoolean("notify_new_messages", false)
        set(value) { prefs.edit().putBoolean("notify_new_messages", value).apply() }

    /** 已见过的最大留言 id，0 表示尚未建立基线（首次只记基线不通知）。 */
    var lastSeenMessageId: Int
        get() = prefs.getInt("last_seen_message_id", 0)
        set(value) { prefs.edit().putInt("last_seen_message_id", value).apply() }

    /** 桌面小组件快照：App 打开/刷新时写入，小组件只读这里。 */
    var widgetMessageTotal: Int
        get() = prefs.getInt("widget_message_total", -1)
        set(value) { prefs.edit().putInt("widget_message_total", value).apply() }

    var widgetPageVersion: String
        get() = prefs.getString("widget_page_version", "") ?: ""
        set(value) { prefs.edit().putString("widget_page_version", value).apply() }

    var widgetUpdatedAt: String
        get() = prefs.getString("widget_updated_at", "") ?: ""
        set(value) { prefs.edit().putString("widget_updated_at", value).apply() }

    // ---- 进页缓存秒开：独立文件存储，避免大列表 JSON 拖慢 SharedPreferences ----

    var cachedDriveJson: String?
        get() = readCache("cache_drive")
        set(value) { writeCache("cache_drive", value) }

    var cachedAnkiJson: String?
        get() = readCache("cache_anki")
        set(value) { writeCache("cache_anki", value) }

    var cachedTrashJson: String?
        get() = readCache("cache_trash")
        set(value) { writeCache("cache_trash", value) }

    var cachedAssetsJson: String?
        get() = readCache("cache_assets")
        set(value) { writeCache("cache_assets", value) }

    var cachedAccountsJson: String?
        get() = readCache("cache_accounts")
        set(value) { writeCache("cache_accounts", value) }

    var cachedUsersJson: String?
        get() = readCache("cache_users")
        set(value) { writeCache("cache_users", value) }

    fun clearPageCache() {
        runCatching { cacheDir.listFiles()?.forEach { it.delete() } }
        prefs.edit()
            .remove("cache_drive").remove("cache_anki").remove("cache_trash")
            .remove("cache_assets").remove("cache_accounts").remove("cache_users")
            .apply()
    }

    fun clearSiteUser() {
        prefs.edit().remove("site_user_name").remove("site_user_password")
            .remove("site_user_json").remove("site_user_expires_at").commit()
    }

    // ---- 本地操作日志：只存本机，最多保留最近 200 条（新的在前） ----

    fun loadOperationLog(): List<OperationLogEntry> =
        AdminDataParser.decodeOperationLog(prefs.getString("operation_log", null))

    /** 追加一条并落盘，返回更新后的完整列表（新的在前）。同步防并发追加互相覆盖。 */
    @Synchronized
    fun appendOperationLog(
        action: String,
        detail: String,
        success: Boolean = true,
    ): List<OperationLogEntry> {
        val entry = OperationLogEntry(
            timeMillis = System.currentTimeMillis(),
            action = action,
            detail = detail,
            success = success,
        )
        val updated = (listOf(entry) + loadOperationLog())
            .take(AdminDataParser.MAX_OPERATION_LOG)
        prefs.edit()
            .putString("operation_log", AdminDataParser.encodeOperationLog(updated))
            .apply()
        return updated
    }

    fun clearOperationLog() {
        prefs.edit().remove("operation_log").apply()
    }

    // ---- 公告定时发布（本地定时）：App 关闭期间不发，重新打开已到点会补发 ----

    var scheduledAnnouncementText: String
        get() = prefs.getString("scheduled_announcement_text", "") ?: ""
        set(value) { prefs.edit().putString("scheduled_announcement_text", value).apply() }

    /** 定时发布时间（epoch 毫秒），0 表示没有定时。 */
    var scheduledAnnouncementAt: Long
        get() = prefs.getLong("scheduled_announcement_at", 0L)
        set(value) { prefs.edit().putLong("scheduled_announcement_at", value).apply() }

    fun saveScheduledAnnouncement(text: String, atMillis: Long) {
        // commit 同步落盘：apply 异步刷盘时进程被杀，定时会丢/复活
        prefs.edit()
            .putString("scheduled_announcement_text", text)
            .putLong("scheduled_announcement_at", atMillis)
            .commit()
    }

    fun clearScheduledAnnouncement() {
        prefs.edit()
            .remove("scheduled_announcement_text")
            .remove("scheduled_announcement_at")
            .commit()
    }

    companion object {
        private const val SECRET_PREFIX = "enc:v1:"
        private val sessionGeneration = AtomicLong(0L)
    }
}

/**
 * Keystore 支持的 AES-256-GCM 加解密（平台 API，无第三方依赖）。
 * 密文格式：Base64(iv) + ":" + Base64(ciphertext)。任何失败返回 null，
 * 调用方按未登录/未填处理，不崩溃、不降级明文。
 */
private object SecretCipher {
    private const val KEY_ALIAS = "kotiya_admin_prefs_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128

    @Synchronized
    fun encrypt(plain: String): String? = runCatchingRethrowCancellation {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val iv = cipher.iv
        val cipherText = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        AndroidBase64.encodeToString(iv, AndroidBase64.NO_WRAP) + ":" +
            AndroidBase64.encodeToString(cipherText, AndroidBase64.NO_WRAP)
    }.getOrNull()

    @Synchronized
    fun decrypt(encoded: String): String? = runCatchingRethrowCancellation {
        val parts = encoded.split(":", limit = 2)
        require(parts.size == 2)
        val iv = AndroidBase64.decode(parts[0], AndroidBase64.NO_WRAP)
        val cipherText = AndroidBase64.decode(parts[1], AndroidBase64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(
            Cipher.DECRYPT_MODE,
            secretKey(),
            GCMParameterSpec(GCM_TAG_BITS, iv),
        )
        String(cipher.doFinal(cipherText), Charsets.UTF_8)
    }.getOrNull()

    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let {
            return it.secretKey
        }
        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            "AndroidKeyStore",
        )
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }
}

class SupabaseClient(private val prefs: AdminPrefs) {
    /** 并发请求同时发现过期时只续期一次，其余等结果。 */
    private val refreshMutex = Mutex()
    private val siteUserMutex = Mutex()
    companion object {
        // Public Supabase publishable key, guarded by Row Level Security on the server.
        const val BASE_URL = "https://zfiadjblxybzfgqmdsby.supabase.co"
        private const val ANON_KEY = "sb_publishable_N9uKbceVZGmv79sWJAgISA_mEmyIrzm"
    }

    private suspend fun request(
        path: String,
        method: String = "GET",
        body: JSONObject? = null,
        useAuth: Boolean = false,
        prefer: String? = null,
    ): Pair<Int, String> {
        val (code, text, _) = requestFull(path, method, body, useAuth, prefer)
        return code to text
    }

    /** 续期结果：被服务端拒绝（refresh_token 失效/轮换）与网络暂时失败要分开，前者走重新登录，后者保留会话重试。 */
    private enum class RefreshOutcome { SUCCESS, REJECTED, UNAVAILABLE }

    /**
     * 带自动续期的请求：access token 将过期先续期；收到 401 续期后重试一次。
     * 续期被服务端拒绝（如预览注入后网页端轮换了 refresh_token）直接回 401，
     * 交上层清会话走重新登录，不再拿旧 token 硬发、把续期的 400 误报到业务接口上。
     * 网络暂时失败则保留会话：先用旧 token 试，仍 401 时回 -1 提示重试，不误登出。
     */
    private suspend fun requestFull(
        path: String,
        method: String = "GET",
        body: JSONObject? = null,
        useAuth: Boolean = false,
        prefer: String? = null,
    ): Triple<Int, String, Map<String, String>> {
        // 请求在途期间退出登录（generation 变化）后，旧结果一律作废，
        // 不让上层拿它回填已清空的界面或触发续期写回
        val generation = prefs.currentSessionGeneration()
        if (useAuth && prefs.token != null && isExpiringSoon()) {
            if (refreshSession(staleToken = prefs.token) == RefreshOutcome.REJECTED &&
                !(prefs.refreshToken == null && !isTokenExpired())
            ) {
                return Triple(
                    401,
                    """{"code":"session_expired","message":"登录已过期，请重新登录"}""",
                    emptyMap(),
                )
            }
        }
        val usedToken = prefs.token
        val first = requestOnce(path, method, body, useAuth, prefer)
        if (useAuth && generation != prefs.currentSessionGeneration()) {
            return Triple(
                401,
                """{"code":"session_expired","message":"登录已过期，请重新登录"}""",
                emptyMap(),
            )
        }
        if (useAuth && first.first == 401 && prefs.refreshToken != null) {
            when (refreshSession(staleToken = usedToken)) {
                RefreshOutcome.SUCCESS -> {
                    if (generation != prefs.currentSessionGeneration()) {
                        return Triple(
                            401,
                            """{"code":"session_expired","message":"登录已过期，请重新登录"}""",
                            emptyMap(),
                        )
                    }
                    return requestOnce(path, method, body, useAuth, prefer)
                }
                RefreshOutcome.UNAVAILABLE ->
                    return Triple(-1, "网络暂时失败，登录状态已保留，请稍后重试", emptyMap())
                RefreshOutcome.REJECTED -> Unit // 原样回 401，上层走重新登录
            }
        }
        return first
    }

    /**
     * 是否将过期（60 秒余量，与网页端 freshAdminToken 一致）：
     * 优先解 JWT 的 exp——旧会话 expires_at=0 也能判准；
     * 解不出再用落盘的 expires_at；两者都未知按将过期处理，先试续期。
     */
    private fun isExpiringSoon(): Boolean {
        val expiresAt = tokenExpiresAt() ?: return true
        return expiresAt <= System.currentTimeMillis() / 1000 + 60
    }

    private fun isTokenExpired(): Boolean {
        val expiresAt = tokenExpiresAt() ?: return false
        return expiresAt <= System.currentTimeMillis() / 1000
    }

    private fun tokenExpiresAt(token: String? = prefs.token): Long? =
        jwtExp(token) ?: prefs.expiresAt.takeIf { it > 0 }

    /** 解 JWT payload 的 exp（epoch 秒），解不出返回 null。只读过期时间，不验签（验签在服务端）。 */
    private fun jwtExp(token: String?): Long? {
        val payload = token?.split('.')?.getOrNull(1)?.takeIf { it.isNotBlank() } ?: return null
        return runCatchingRethrowCancellation {
            val json = JSONObject(String(Base64.getUrlDecoder().decode(payload), Charsets.UTF_8))
            json.optLong("exp", 0L).takeIf { it > 0 }
        }.getOrNull()
    }

    /** 用 refresh_token 换新会话并落盘；并发只执行一次。 */
    private suspend fun refreshSession(staleToken: String?): RefreshOutcome = refreshMutex.withLock {
        // 续期在途期间若已退出登录（generation 变化），结果不写回
        val generation = prefs.currentSessionGeneration()
        // 等锁期间别的协程可能已经续好：token 变了且不再临近过期就直接用
        val current = prefs.token
        if (current != null && current != staleToken && !isExpiringSoon()) {
            return@withLock RefreshOutcome.SUCCESS
        }
        val refreshToken = prefs.refreshToken ?: return@withLock RefreshOutcome.REJECTED
        val payload = JSONObject().put("refresh_token", refreshToken)
        val (code, out, _) = requestOnce(
            path = "/auth/v1/token?grant_type=refresh_token",
            method = "POST",
            body = payload,
            useAuth = false,
        )
        when {
            code in 200..299 ->
                if (saveSessionFromResponse(
                        out,
                        fallbackRefreshToken = refreshToken,
                        expectedGeneration = generation,
                    )
                ) {
                    RefreshOutcome.SUCCESS
                } else {
                    RefreshOutcome.REJECTED
                }
            // invalid_grant 等：refresh_token 已失效/被轮换，只能重新登录
            code == 400 || code == 401 || code == 403 -> RefreshOutcome.REJECTED
            // -1 网络异常、429、5xx：暂时失败，保留会话稍后重试
            else -> RefreshOutcome.UNAVAILABLE
        }
    }

    /** 解析登录/续期响应并存会话，返回是否成功。 */
    private fun saveSessionFromResponse(
        json: String,
        fallbackRefreshToken: String? = null,
        expectedGeneration: Long? = null,
    ): Boolean {
        val obj = runCatchingRethrowCancellation { JSONObject(json) }.getOrNull() ?: return false
        val accessToken = obj.optString("access_token", "").trim()
        if (accessToken.isEmpty()) return false
        val refreshToken = obj.optString("refresh_token", "").trim()
            .ifEmpty { fallbackRefreshToken }
        var expiresAt = obj.optLong("expires_at", 0L)
        if (expiresAt <= 0) expiresAt = jwtExp(accessToken) ?: 0L
        if (expiresAt <= 0) {
            val expiresIn = obj.optLong("expires_in", 0L)
            if (expiresIn > 0) expiresAt = System.currentTimeMillis() / 1000 + expiresIn
        }
        return prefs.saveSession(
            accessToken,
            refreshToken,
            expiresAt,
            expectedGeneration = expectedGeneration,
        )
    }

    private suspend fun requestOnce(
        path: String,
        method: String = "GET",
        body: JSONObject? = null,
        useAuth: Boolean = false,
        prefer: String? = null,
    ): Triple<Int, String, Map<String, String>> = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(BASE_URL + path).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 15_000
                readTimeout = 15_000
                setRequestProperty("apikey", ANON_KEY)
                setRequestProperty("Content-Type", "application/json")
                if (prefer != null) setRequestProperty("Prefer", prefer)
                // 先取到局部变量再判空：prefs.token 每次读都解密，
                // 判空与 !! 之间若被退出登录清掉会 NPE
                val authToken = if (useAuth) prefs.token else null
                val bearer = authToken ?: ANON_KEY
                setRequestProperty("Authorization", "Bearer $bearer")
                if (body != null) {
                    doOutput = true
                    outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                }
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            // 限量读取：接口都带 limit，正常响应远小于上限；
            // readText() 无上限时异常大响应（错误页/被劫持）会直接 OOM
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { reader ->
                readTextLimited(reader, MAX_RESPONSE_CHARS)
            } ?: ""
            val headers = connection.headerFields.entries
                .filter { it.key != null }
                .associate { it.key.lowercase() to (it.value.firstOrNull() ?: "") }
            Triple(code, text, headers)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Triple(-1, e.message ?: "网络请求失败", emptyMap())
        } finally {
            connection?.disconnect()
        }
    }

    suspend fun login(email: String, password: String): ApiResult<String> {
        // 登录在途期间若会话被清（退出/失效），结果不写回
        val generation = prefs.currentSessionGeneration()
        val payload = JSONObject()
            .put("email", email.trim())
            .put("password", password)
        val (code, out) = request(
            path = "/auth/v1/token?grant_type=password",
            method = "POST",
            body = payload,
            useAuth = false,
        )
        if (code in 200..299) {
            if (!saveSessionFromResponse(out, expectedGeneration = generation)) {
                return ApiResult.Error("登录返回缺少访问令牌", code)
            }
            // 登录即校验管理员：普通网站账号也能过 Auth，但进后台后每个
            // 接口都会被服务端拒绝、界面一片报错。保存会话后立刻调
            // admin_list_users（仅管理员可调）探活；明确被拒或探活失败
            // 一律清会话拒绝登录（fail-closed），不留半登录状态让冷启动
            // 拿 prefs 里的 token 绕过校验。
            when (val probe = listRegisteredUsers()) {
                is ApiResult.Success -> {
                    prefs.email = email.trim()
                    return ApiResult.Success(prefs.token ?: "")
                }
                ApiResult.Unauthorized -> {
                    prefs.clearSession()
                    return ApiResult.Error("登录状态校验失败，请重新登录", 401)
                }
                is ApiResult.Error -> {
                    prefs.clearSession()
                    return if (probe.code == 403) {
                        ApiResult.Error("该账号不是管理员，不能登录管理后台", probe.code)
                    } else {
                        ApiResult.Error("管理员身份校验失败：${probe.message}", probe.code)
                    }
                }
            }
        }
        return if (code == 400 || code == 401) {
            ApiResult.Error("登录失败，请检查邮箱和密码", code)
        } else {
            ApiResult.Error("登录失败" + errorSuffix(code, out), code)
        }
    }

    /**
     * 普通账号自动登录：用设置页存的账号名+密码调 Supabase Auth 换 token，
     * 返回网页端 localStorage 'kotiya-user' 的 JSON 字符串
     * {name,email,token,refresh}（与 index.html 登录成功时存的格式一致）。
     * 未填账号/密码或登录失败返回 null（预览只注入管理员 token）。
     * 缓存未过期（留 60 秒余量）直接复用，不覆盖管理员会话。
     */
    /** 最近一次普通账号换 token 失败原因（供设置页保存时提示，不再静默失败）。 */
    @Volatile var siteUserLastError: String? = null
        private set

    /**
     * 管理员 token 注入前确保未过期：将过期先续期，避免把过期 token 注入预览。
     * 续期被拒绝且 token 已过期时返回 null（预览按访客打开），
     * 主 App 下一次请求会回 401 走重新登录；网络暂时失败且 token 还没过期则照常注入。
     */
    suspend fun ensureAdminToken(): String? {
        val generation = prefs.currentSessionGeneration()
        val token = prefs.token ?: return null
        if (!isExpiringSoon()) return token
        val outcome = refreshSession(staleToken = token)
        // 续期期间已退出登录：不再把 token 交给预览注入
        if (generation != prefs.currentSessionGeneration()) return null
        return when (outcome) {
            RefreshOutcome.SUCCESS -> prefs.token
            RefreshOutcome.REJECTED ->
                if (prefs.refreshToken == null && !isTokenExpired()) token else null
            RefreshOutcome.UNAVAILABLE -> if (isTokenExpired()) null else token
        }
    }

    /**
     * 冷启动/回前台管理员核验：只在 token 过期（或将过期）时才做。
     * 未过期直接放行不联网探活，进页秒开；过期先续期，续期成功再
     * admin_list_users 探活一次确认仍是管理员。返回 false = 会话失效，
     * 上层走重新登录。网络暂时失败且 token 未真过期时放行不误踢。
     */
    suspend fun verifyAdminIfExpired(): Boolean {
        val token = prefs.token ?: return false
        if (!isExpiringSoon()) return true
        val generation = prefs.currentSessionGeneration()
        val outcome = refreshSession(staleToken = token)
        if (generation != prefs.currentSessionGeneration()) return false
        return when (outcome) {
            RefreshOutcome.SUCCESS ->
                listRegisteredUsers() is ApiResult.Success
            RefreshOutcome.REJECTED -> false
            RefreshOutcome.UNAVAILABLE -> !isTokenExpired()
        }
    }

    suspend fun siteUserJsonForPreview(forceRefresh: Boolean = false): String? = siteUserMutex.withLock {
        val name = prefs.siteUserName.trim()
        val password = prefs.siteUserPassword
        if (name.isEmpty() || password.isEmpty()) {
            siteUserLastError = "未填普通账号名或密码"
            return@withLock null
        }
        val cached = prefs.siteUserJson
        if (!forceRefresh && cached != null && prefs.siteUserExpiresAt > System.currentTimeMillis() / 1000 + 60 &&
            runCatchingRethrowCancellation { JSONObject(cached).optString("name") == name }.getOrDefault(false)
        ) return@withLock cached
        val email = siteUserEmailFor(name)
        val payload = JSONObject().put("email", email).put("password", password)
        val (code, out) = request(
            path = "/auth/v1/token?grant_type=password",
            method = "POST",
            body = payload,
            useAuth = false,
        )
        if (code !in 200..299) {
            val err = runCatchingRethrowCancellation { JSONObject(out) }.getOrNull()
            val detail = err?.optString("error_description", "")?.takeIf { it.isNotBlank() }
                ?: err?.optString("msg", "")?.takeIf { it.isNotBlank() }
                ?: err?.optString("message", "")?.takeIf { it.isNotBlank() }
            siteUserLastError = if (code == 400 || code == 401) {
                "普通账号名或密码不对（$code）"
            } else {
                "普通账号登录失败（$code）" + (detail?.let { "：$it" } ?: "")
            }
            return@withLock null
        }
        val obj = runCatchingRethrowCancellation { JSONObject(out) }.getOrNull() ?: run {
            siteUserLastError = "普通账号登录返回解析失败"
            return@withLock null
        }
        val accessToken = obj.optString("access_token", "").trim()
        if (accessToken.isEmpty()) {
            siteUserLastError = "普通账号登录返回缺少访问令牌"
            return@withLock null
        }
        val refreshToken = obj.optString("refresh_token", "").trim()
        val refreshValue: Any = if (refreshToken.isEmpty()) JSONObject.NULL else refreshToken
        val json = JSONObject()
            .put("name", name)
            .put("email", email)
            .put("token", accessToken)
            .put("refresh", refreshValue)
            .toString()
        var expiresAt = obj.optLong("expires_at", 0L)
        if (expiresAt <= 0) {
            val expiresIn = obj.optLong("expires_in", 0L)
            if (expiresIn > 0) expiresAt = System.currentTimeMillis() / 1000 + expiresIn
        }
        // 写回前复查账号没被改/清：换 token 在途期间用户在设置里改了
        // 普通账号或退出了登录（clearSiteUser），旧账号的 token 写回
        // 会让预览仍按旧账号自动登录。账号或密码对不上就丢弃本次结果。
        if (prefs.siteUserName.trim() != name || prefs.siteUserPassword != password) {
            siteUserLastError = "普通账号已变更，本次验证结果已丢弃"
            return@withLock null
        }
        prefs.siteUserJson = json
        prefs.siteUserExpiresAt = expiresAt
        siteUserLastError = null
        json
    }

    /** 与网页端 emailFor(name) 对齐：纯 a-z0-9 用原名，中文等用 UTF-8 hex，长名用 SHA-256 前 28 字节 hex。 */
    private fun siteUserEmailFor(name: String): String {
        val n = name.trim().lowercase()
        if (n.matches(Regex("^[a-z0-9]+$"))) return "$n@kotiya.local"
        val bytes = n.toByteArray(Charsets.UTF_8)
        val hexBytes = if (bytes.size <= 28) bytes
            else java.security.MessageDigest.getInstance("SHA-256").digest(bytes).copyOf(28)
        return "u" + hexBytes.joinToString("") { "%02x".format(it.toInt() and 0xff) } + "@kotiya.local"
    }

    suspend fun fetchMessages(): ApiResult<List<GuestMessage>> {
        val (code, out) = request(
            path = "/rest/v1/guestbook?select=id,name,text,created_at&order=created_at.desc&limit=200",
            method = "GET",
            useAuth = true,
        )
        return when {
            code == 401 -> ApiResult.Unauthorized
            code in 200..299 -> runCatchingRethrowCancellation {
                ApiResult.Success(AdminDataParser.parseMessages(out))
            }.getOrElse {
                ApiResult.Error("留言解析失败", code)
            }
            else -> ApiResult.Error("留言加载失败（$code）", code)
        }
    }

    /** 服务端审计日志（只读，与 iOS/网页同一张 admin_audit_log）。 */
    suspend fun fetchServerAudit(): ApiResult<List<ServerAuditEntry>> {
        val (code, out) = request(
            path = "/rest/v1/admin_audit_log?select=*&order=created_at.desc&limit=100",
            method = "GET",
            useAuth = true,
        )
        return when {
            code == 401 -> ApiResult.Unauthorized
            code in 200..299 -> runCatchingRethrowCancellation {
                ApiResult.Success(AdminDataParser.parseServerAudit(out))
            }.getOrElse {
                ApiResult.Error("审计日志解析失败", code)
            }
            else -> ApiResult.Error("审计日志加载失败（$code）", code)
        }
    }

    suspend fun deleteMessage(id: Int): ApiResult<Unit> {
        // return=representation 核对实际删除行数：RLS 过滤掉目标行时
        // PostgREST 可能仍回 204 空结果，只看状态码会假报删除成功
        val (code, out) = request(
            path = "/rest/v1/guestbook?id=eq.$id",
            method = "DELETE",
            useAuth = true,
            prefer = "return=representation",
        )
        return when {
            code == 401 -> ApiResult.Unauthorized
            code in 200..299 -> {
                val deleted = runCatchingRethrowCancellation {
                    org.json.JSONArray(out).length()
                }.getOrDefault(0)
                if (deleted > 0) {
                    ApiResult.Success(Unit)
                } else {
                    ApiResult.Error("删除失败：留言不存在或无权删除", code)
                }
            }
            else -> ApiResult.Error("删除失败（$code）", code)
        }
    }

    suspend fun fetchAnnouncement(): ApiResult<String> {
        val (code, out) = request(
            path = "/rest/v1/site_config?select=value&key=eq.announcement",
            method = "GET",
            useAuth = true,
        )
        return when {
            code == 401 -> ApiResult.Unauthorized
            code in 200..299 -> runCatchingRethrowCancellation {
                ApiResult.Success(AdminDataParser.parseAnnouncement(out))
            }.getOrElse {
                ApiResult.Error("公告解析失败", code)
            }
            else -> ApiResult.Error("公告读取失败（$code）", code)
        }
    }

    /** 开屏视频开关：读 site_config.gate_enabled（与网页后台 gate 模块一致）。 */
    suspend fun fetchGateEnabled(): ApiResult<Boolean> {
        val (code, out) = request(
            path = "/rest/v1/site_config?select=value&key=eq.gate_enabled",
            method = "GET",
            useAuth = true,
        )
        return when {
            code == 401 -> ApiResult.Unauthorized
            code in 200..299 -> runCatchingRethrowCancellation {
                ApiResult.Success(AdminDataParser.parseGateEnabled(out))
            }.getOrElse {
                ApiResult.Error("开屏开关解析失败", code)
            }
            else -> ApiResult.Error("开屏开关读取失败（$code）", code)
        }
    }

    /** 写开屏开关：upsert gate_enabled = '1'/'0'，需管理员 token（同公告）。 */
    suspend fun updateGateEnabled(enabled: Boolean): ApiResult<Boolean> {
        val payload = JSONObject()
            .put("key", "gate_enabled")
            .put("value", if (enabled) "1" else "0")
        val (code, _) = request(
            path = "/rest/v1/site_config",
            method = "POST",
            body = payload,
            useAuth = true,
            prefer = "resolution=merge-duplicates",
        )
        return when {
            code == 401 -> ApiResult.Unauthorized
            code in 200..299 -> ApiResult.Success(enabled)
            else -> ApiResult.Error("开屏开关保存失败（$code）", code)
        }
    }

    // ---- drive 私有化：签名 URL 读取、<user_id>/files|anki/ 双路径兼容、
    //      删除先移 trash/、gate/头像切 assets 公开桶（兼容旧 drive 地址） ----

    /** 单次 list 原始结果：文件 + 文件夹名，分页拉满（不再在 1000 项处静默截断）。 */
    private suspend fun listStorageEntries(
        bucket: String,
        prefix: String,
        limit: Int = 1000,
    ): ApiResult<Pair<List<DriveFile>, List<String>>> {
        val allFiles = mutableListOf<DriveFile>()
        val allFolders = mutableListOf<String>()
        var offset = 0
        while (true) {
            val payload = JSONObject()
                .put("prefix", prefix)
                .put("limit", limit)
                .put("offset", offset)
                .put("sortBy", JSONObject().put("column", "updated_at").put("order", "desc"))
            val (code, out) = request(
                path = "/storage/v1/object/list/$bucket",
                method = "POST",
                body = payload,
                useAuth = true,
            )
            when {
                code == 401 -> return ApiResult.Unauthorized
                code in 200..299 -> {
                    val page = runCatchingRethrowCancellation {
                        AdminDataParser.parseDriveFiles(out, prefix, bucket) to
                            AdminDataParser.parseDriveFolders(out)
                    }.getOrElse {
                        return ApiResult.Error("网盘文件解析失败", code)
                    }
                    allFiles += page.first
                    allFolders += page.second
                    val pageCount = page.first.size + page.second.size
                    if (pageCount < limit) break
                    offset += pageCount
                }
                else -> return ApiResult.Error("网盘列表加载失败（$code）", code)
            }
        }
        return ApiResult.Success(allFiles to allFolders)
    }

    /** 递归列出某前缀下全部文件（深度封顶防环），覆盖 <uid>/anki/media/ 等嵌套目录。 */
    private suspend fun listStorageRecursive(
        bucket: String,
        prefix: String,
        depth: Int = 0,
        maxDepth: Int = 4,
    ): ApiResult<List<DriveFile>> {
        val entries = when (val res = listStorageEntries(bucket, prefix)) {
            is ApiResult.Success -> res.data
            ApiResult.Unauthorized -> return ApiResult.Unauthorized
            is ApiResult.Error -> return res
        }
        val out = entries.first.toMutableList()
        if (depth < maxDepth) {
            for (folder in entries.second) {
                when (val sub = listStorageRecursive(bucket, "$prefix$folder/", depth + 1, maxDepth)) {
                    is ApiResult.Success -> out += sub.data
                    ApiResult.Unauthorized -> return ApiResult.Unauthorized
                    is ApiResult.Error -> return sub
                }
            }
        }
        return ApiResult.Success(out)
    }

    data class DriveSnapshot(
        val driveFiles: List<DriveFile>,
        val ankiFiles: List<DriveFile>,
        val trashFiles: List<DriveFile>,
        val assetFiles: List<DriveFile>,
        val accounts: List<SiteAccount>,
    )

    /** 一次拉齐网盘全部区域：drive 根目录只列一次，子目录受限并发拉取。 */
    suspend fun loadDriveSnapshot(): ApiResult<DriveSnapshot> = coroutineScope {
        val rootDeferred = async { listStorageEntries("drive", "") }
        val assetsDeferred = async { listAssetFiles() }
        val accountsDeferred = async { listAccounts() }

        val root = when (val res = rootDeferred.await()) {
            is ApiResult.Success -> res.data
            ApiResult.Unauthorized -> return@coroutineScope ApiResult.Unauthorized
            is ApiResult.Error -> return@coroutineScope res
        }

        val sem = Semaphore(6)
        val userFolders = root.second.filterNot {
            it in setOf("anki", "avatars", "trash", "files", "assets")
        }
        val knownSubPrefixes = buildList {
            if ("anki" in root.second) add("anki/")
            if ("trash" in root.second) add("trash/")
            if ("files" in root.second) add("files/")
            if ("avatars" in root.second) add("avatars/")
            for (folder in userFolders) {
                add("$folder/")
            }
        }

        val subResults = knownSubPrefixes.map { prefix ->
            async {
                sem.withPermit {
                    listStorageRecursive("drive", prefix)
                }
            }
        }.awaitAll()

        val allDrive = root.first.toMutableList()
        for (res in subResults) {
            when (res) {
                is ApiResult.Success -> allDrive += res.data
                ApiResult.Unauthorized -> return@coroutineScope ApiResult.Unauthorized
                is ApiResult.Error -> return@coroutineScope res
            }
        }

        val assets = when (val res = assetsDeferred.await()) {
            is ApiResult.Success -> res.data
            ApiResult.Unauthorized -> return@coroutineScope ApiResult.Unauthorized
            is ApiResult.Error -> return@coroutineScope res
        }
        val accounts = when (val res = accountsDeferred.await()) {
            is ApiResult.Success -> res.data
            ApiResult.Unauthorized -> return@coroutineScope ApiResult.Unauthorized
            is ApiResult.Error -> return@coroutineScope res
        }

        val deduped = allDrive
            .filterNot { it.name == ".emptyFolderPlaceholder" }
            .distinctBy { it.path }
            .sortedByDescending { it.updatedAt }

        val trash = deduped.filter { it.isTrash }
        val anki = deduped.filter { !it.isTrash && (it.path.startsWith("anki/") || it.path.contains("/anki/")) }
        val normal = deduped.filterNot { it.isTrash || it.path.startsWith("anki/") || it.path.contains("/anki/") }

        ApiResult.Success(
            DriveSnapshot(
                driveFiles = normal,
                ankiFiles = anki,
                trashFiles = trash,
                assetFiles = assets,
                accounts = accounts,
            ),
        )
    }

    /** 网盘普通文件（兼容单调入口）。 */
    suspend fun listDriveFiles(): ApiResult<List<DriveFile>> =
        when (val res = loadDriveSnapshot()) {
            is ApiResult.Success -> ApiResult.Success(res.data.driveFiles)
            ApiResult.Unauthorized -> ApiResult.Unauthorized
            is ApiResult.Error -> res
        }

    /** 学习同步包（兼容单调入口）。 */
    suspend fun listAnkiFiles(): ApiResult<List<DriveFile>> =
        when (val res = loadDriveSnapshot()) {
            is ApiResult.Success -> ApiResult.Success(res.data.ankiFiles)
            ApiResult.Unauthorized -> ApiResult.Unauthorized
            is ApiResult.Error -> res
        }

    /** 回收站（兼容单调入口）。 */
    suspend fun listTrashFiles(): ApiResult<List<DriveFile>> =
        when (val res = loadDriveSnapshot()) {
            is ApiResult.Success -> ApiResult.Success(res.data.trashFiles)
            ApiResult.Unauthorized -> ApiResult.Unauthorized
            is ApiResult.Error -> res
        }

    /**
     * assets 公开桶系统文件（gate 视频等）：读失败原样报错，
     * 不再按空列表伪装成「没有系统文件」；上层保留旧数据并提示。
     */
    suspend fun listAssetFiles(): ApiResult<List<DriveFile>> =
        when (val res = listStorageEntries("assets", "")) {
            is ApiResult.Success -> ApiResult.Success(res.data.first)
            ApiResult.Unauthorized -> ApiResult.Unauthorized
            is ApiResult.Error -> res
        }

    /**
     * 删除网盘文件 = 先移进回收站 trash/（扁平命名带时间戳与原路径），
     * 真删在回收站清理入口二次确认后走 deleteTrashFile。
     * 双保险：学习同步包 / 头像 / gate 视频永不从后台删除（新旧路径都拦）。
     * 参数为完整 path（旧实现传 name，同名不同目录会删错，已改）。
     */
    suspend fun deleteDriveFile(path: String): ApiResult<Unit> {
        if (path.startsWith("anki/") || path.startsWith("avatars/") ||
            path.contains("/anki/") || path.contains("/avatars/") ||
            path.substringAfterLast('/') in setOf("gate.mp4", "gate-v2.mp4", "gate-v3.mp4")
        ) {
            return ApiResult.Error("受保护文件不能删除")
        }
        if (path.startsWith("trash/") || path.contains("/trash/")) {
            return deleteTrashFile(path)
        }
        val destination = "trash/" + System.currentTimeMillis() + "__" +
            path.replace("/", "__")
        val payload = JSONObject()
            .put("bucketId", "drive")
            .put("sourceKey", path)
            .put("destinationKey", destination)
        val (code, out) = request(
            path = "/storage/v1/object/move",
            method = "POST",
            body = payload,
            useAuth = true,
        )
        return when {
            code == 401 -> ApiResult.Unauthorized
            code in 200..299 -> ApiResult.Success(Unit)
            else -> ApiResult.Error("移到回收站失败" + errorSuffix(code, out), code)
        }
    }

    /** 回收站真删（清理入口二次确认后调用）；只允许删 trash/ 下的文件。 */
    suspend fun deleteTrashFile(path: String): ApiResult<Unit> {
        if (!path.startsWith("trash/") && !path.contains("/trash/")) {
            return ApiResult.Error("只能清理回收站里的文件")
        }
        val (code, out) = request(
            path = "/storage/v1/object/drive/" + encodePathSegment(path),
            method = "DELETE",
            useAuth = true,
        )
        return when {
            code == 401 -> ApiResult.Unauthorized
            code in 200..299 -> ApiResult.Success(Unit)
            else -> ApiResult.Error("回收站清理失败" + errorSuffix(code, out), code)
        }
    }

    /**
     * 文件读取地址：assets 公开桶直链；drive 私有桶走签名 URL（1 小时），
     * 签名失败时回退旧公开直链（关桶前兼容，关桶后签名是唯一通路）。
     */
    suspend fun driveFileReadUrl(file: DriveFile): String {
        val encodedPath = file.path.split('/').joinToString("/") { segment ->
            URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
        }
        if (file.bucket == "assets") {
            return "$BASE_URL/storage/v1/object/public/assets/$encodedPath"
        }
        val payload = JSONObject().put("expiresIn", 3600)
        val (code, out) = request(
            path = "/storage/v1/object/sign/drive/$encodedPath",
            method = "POST",
            body = payload,
            useAuth = true,
        )
        if (code in 200..299) {
            val signed = runCatchingRethrowCancellation {
                JSONObject(out).optString("signedURL", "")
            }.getOrDefault("")
            if (signed.isNotBlank()) {
                return if (signed.startsWith("http")) signed
                else "$BASE_URL/storage/v1$signed"
            }
        }
        return ""
    }

    private fun encodePathSegment(name: String): String =
        URLEncoder.encode(name, "UTF-8")
            .replace("+", "%20")
            .replace("%2F", "/")

    /**
     * 推断账号（补充）：头像已切 assets/avatars/<名字>.jpg，兼容旧
     * drive/avatars/；两边合并按名字去重（assets 优先）补头像信息，
     * 完整注册名单走 listRegisteredUsers 的服务端函数。
     */
    suspend fun listAccounts(): ApiResult<List<SiteAccount>> {
        val merged = LinkedHashMap<String, SiteAccount>()
        // 旧 drive 头像先垫底，assets 新头像覆盖
        for ((bucket, isAssets) in listOf("drive" to false, "assets" to true)) {
            val payload = JSONObject()
                .put("prefix", "avatars/")
                .put("limit", 200)
                .put("offset", 0)
                .put("sortBy", JSONObject().put("column", "updated_at").put("order", "desc"))
            val (code, out) = request(
                path = "/storage/v1/object/list/$bucket",
                method = "POST",
                body = payload,
                useAuth = true,
            )
            when {
                code == 401 -> return ApiResult.Unauthorized
                code in 200..299 -> {
                    // 解析失败不伪装成「没有头像账号」：整表报错保留旧数据
                    val parsed = runCatchingRethrowCancellation {
                        AdminDataParser.parseAccountsFromAvatars(out, bucket)
                    }.getOrElse {
                        return ApiResult.Error("账号列表解析失败", code)
                    }
                    parsed.forEach { account ->
                        merged[account.name.lowercase()] = account
                    }
                }
                // assets 桶还没建时不报错；旧 drive 读失败才算真失败
                isAssets -> Unit
                else -> return ApiResult.Error("账号列表加载失败（$code）", code)
            }
        }
        return ApiResult.Success(merged.values.sortedBy { it.name.lowercase() })
    }

    /**
     * 服务端错误详情透传：把 PostgREST/Auth 返回的 code + message 拼出来显示，
     * 不再只剩一个状态码（如光显示 400 无法定位）。截断防超长文案撑爆界面。
     */
    private fun serverErrorDetail(out: String): String {
        val obj = runCatchingRethrowCancellation { JSONObject(out) }.getOrNull()
            ?: return out.trim().take(160)
        fun field(vararg names: String): String? = names.firstNotNullOfOrNull { name ->
            obj.optString(name, "").trim().takeIf { it.isNotBlank() && it != "null" }
        }
        val code = field("code", "error_code", "error")
        val message = field("message", "msg", "error_description", "details", "hint")
        return listOfNotNull(code, message).joinToString("：").take(240)
    }

    /** 错误文案后缀：（状态码 · 服务端 code：message），无详情时只显示状态码。 */
    private fun errorSuffix(code: Int, out: String): String {
        val detail = serverErrorDetail(out)
        return if (detail.isBlank()) "（$code）" else "（$code · $detail）"
    }

    /**
     * 全部注册用户：服务端函数 admin_list_users（配套 admin-users.sql，
     * 与网页后台一致）。只有管理员 token 能调；SQL 没跑时 404/PGRST202，
     * 明说还没接上，不假装空名单。
     */
    suspend fun listRegisteredUsers(): ApiResult<List<SiteAccount>> {
        val (code, out) = request(
            path = "/rest/v1/rpc/admin_list_users",
            method = "POST",
            body = JSONObject(),
            useAuth = true,
        )
        val errCode = runCatchingRethrowCancellation { JSONObject(out).optString("code", "") }.getOrDefault("")
        return when {
            code == 401 -> ApiResult.Unauthorized
            code in 200..299 -> runCatchingRethrowCancellation {
                ApiResult.Success(AdminDataParser.parseRegisteredUsers(out))
            }.getOrElse {
                ApiResult.Error("全部用户解析失败", code)
            }
            code == 404 || errCode == "PGRST202" ->
                ApiResult.Error("用户服务暂未就绪，请稍后再试", code)
            code == 403 || errCode == "42501" ->
                ApiResult.Error("当前账号不是管理员", code)
            else -> ApiResult.Error("用户列表加载失败（$code）", code)
        }
    }

    /**
     * 点用户设权限：服务端函数 admin_set_user_permission。
     * perm 取 drive / drive_upload / study（邀请码已取消，权限按账号开关）。
     */
    suspend fun setUserPermission(
        account: String,
        perm: String,
        enabled: Boolean,
    ): ApiResult<Unit> {
        val payload = JSONObject()
            .put("target_account", account)
            .put("perm", perm)
            .put("enabled", enabled)
        val (code, out) = request(
            path = "/rest/v1/rpc/admin_set_user_permission",
            method = "POST",
            body = payload,
            useAuth = true,
        )
        val errCode = runCatchingRethrowCancellation { JSONObject(out).optString("code", "") }.getOrDefault("")
        return when {
            code == 401 -> ApiResult.Unauthorized
            code in 200..299 -> ApiResult.Success(Unit)
            code == 404 || errCode == "PGRST202" ->
                ApiResult.Error("权限服务暂未就绪，请稍后再试", code)
            code == 403 || errCode == "42501" ->
                ApiResult.Error("当前账号不是管理员", code)
            else -> ApiResult.Error("权限保存失败（$code）", code)
        }
    }

    /**
     * 删除普通用户：服务端函数 admin_delete_user。
     */
    suspend fun deleteUser(account: String): ApiResult<Unit> {
        if (account.isBlank()) return ApiResult.Error("账号不能为空")
        val payload = JSONObject().put("target_account", account)
        val (code, out) = request(
            path = "/rest/v1/rpc/admin_delete_user",
            method = "POST",
            body = payload,
            useAuth = true,
        )
        val errCode = runCatchingRethrowCancellation { JSONObject(out).optString("code", "") }.getOrDefault("")
        return when {
            code == 401 -> ApiResult.Unauthorized
            code in 200..299 -> ApiResult.Success(Unit)
            code == 404 || errCode == "PGRST202" ->
                ApiResult.Error("删除用户暂不可用，请稍后再试", code)
            code == 403 || errCode == "42501" ->
                ApiResult.Error("当前账号不是管理员", code)
            else -> ApiResult.Error("删除用户失败（$code）", code)
        }
    }

    /**
     * 要求某账号再次验证学习图案：site_config.study_reverify 是
     * {账号名小写: 时间戳} 的 JSON，与网页后台同路；保留其他账号的记录。
     */
    suspend fun requireStudyReverify(name: String): ApiResult<Unit> {
        val key = name.trim().lowercase()
        if (key.isEmpty()) return ApiResult.Error("账号名不能为空")
        val (readCode, readOut) = request(
            path = "/rest/v1/site_config?select=value&key=eq.study_reverify",
            method = "GET",
            useAuth = true,
        )
        if (readCode == 401) return ApiResult.Unauthorized
        // 读失败（网络/5xx）或已有记录解析不了时直接报错、不写回：
        // 旧实现拿空 JSONObject 继续 upsert，会把其他账号的再次验证记录整表抹掉
        if (readCode !in 200..299) {
            return ApiResult.Error(
                "再次验证记录读取失败，为防覆盖已有记录本次未写入，请重试" +
                    errorSuffix(readCode, readOut),
                readCode,
            )
        }
        val map = try {
            val raw = AdminDataParser.parseSiteConfigValue(readOut)
            if (raw.isBlank()) JSONObject() else JSONObject(raw)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return ApiResult.Error(
                "再次验证记录解析失败，为防覆盖已有记录本次未写入",
                readCode,
            )
        }
        map.put(key, System.currentTimeMillis())
        val payload = JSONObject()
            .put("key", "study_reverify")
            .put("value", map.toString())
        val (code, _) = request(
            path = "/rest/v1/site_config",
            method = "POST",
            body = payload,
            useAuth = true,
            prefer = "resolution=merge-duplicates",
        )
        return when {
            code == 401 -> ApiResult.Unauthorized
            code in 200..299 -> ApiResult.Success(Unit)
            else -> ApiResult.Error("再次验证要求保存失败（$code）", code)
        }
    }

    /** 留言总数：PostgREST count=exact，读 Content-Range 的总数部分。 */
    suspend fun fetchMessageCount(): ApiResult<Int> {
        val (code, _, headers) = requestFull(
            path = "/rest/v1/guestbook?select=id&limit=1",
            method = "GET",
            useAuth = true,
            prefer = "count=exact",
        )
        return when {
            code == 401 -> ApiResult.Unauthorized
            code in 200..299 -> {
                val total = headers["content-range"]
                    ?.substringAfter('/', "")
                    ?.toIntOrNull()
                if (total != null) ApiResult.Success(total)
                else ApiResult.Error("留言数解析失败", code)
            }
            else -> ApiResult.Error("留言数加载失败（$code）", code)
        }
    }

    /** 站点页面版本：抓首页 HTML 解析 kotiya-page meta。 */
    suspend fun fetchSitePageVersion(): ApiResult<String> = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL("https://kotiya.kz.ci/").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 15_000
                setRequestProperty("Cache-Control", "no-cache")
            }
            val code = connection.responseCode
            if (code !in 200..299) {
                ApiResult.Error("页面版本读取失败（$code）", code)
            } else {
                // meta 在 head 里，只读前 64KB 足够；read() 单次可能只回
                // 一小块就返回，循环读满/到 EOF，避免 meta 还没读到就误判解析失败
                val html = connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                    readTextLimited(reader, 64 * 1024, truncate = true)
                }
                val version = AdminDataParser.parsePageVersion(html)
                if (version != null) ApiResult.Success(version)
                else ApiResult.Error("页面版本解析失败", code)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ApiResult.Error(e.message ?: "页面版本读取失败")
        } finally {
            connection?.disconnect()
        }
    }

    // ---- 定时公告（服务端统一）：三端只写 scheduled_announcements 表，
    //      由 Supabase pg_cron 执行器到点发布（见 supabase/scheduled_announcements.sql）。
    //      本地定时已废弃，旧本地定时由 MainActivity 迁移上表后清除。 ----
    suspend fun listScheduledAnnouncements(): ApiResult<List<ScheduledAnnouncement>> {
        val (code, out) = request(
            path = "/rest/v1/scheduled_announcements?select=id,text,publish_at,status" +
                "&status=eq.pending&order=publish_at.asc&limit=50",
            method = "GET", useAuth = true,
        )
        return when {
            code == 401 -> ApiResult.Unauthorized
            code in 200..299 -> runCatchingRethrowCancellation {
                val arr = org.json.JSONArray(out)
                ApiResult.Success(buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val at = parseIsoInstantMillis(o.optString("publish_at", "")) ?: continue
                        add(
                            ScheduledAnnouncement(
                                id = o.optLong("id"),
                                text = o.optString("text"),
                                publishAtMillis = at,
                                status = o.optString("status", "pending"),
                            ),
                        )
                    }
                })
            }.getOrElse { ApiResult.Error("定时列表加载失败", code) }
            else -> ApiResult.Error("定时列表加载失败（$code）", code)
        }
    }

    suspend fun createScheduledAnnouncement(rawText: String, atMillis: Long): ApiResult<Long> {
        val payload = JSONObject()
            .put("text", AdminDataParser.sanitizeAnnouncement(rawText))
            .put("publish_at", java.time.Instant.ofEpochMilli(atMillis).toString())
            .put("status", "pending")
        val (code, out) = request(
            path = "/rest/v1/scheduled_announcements", method = "POST",
            body = payload, useAuth = true, prefer = "return=representation",
        )
        return when {
            code == 401 -> ApiResult.Unauthorized
            code in 200..299 -> ApiResult.Success(
                runCatching { org.json.JSONArray(out).getJSONObject(0).optLong("id") }.getOrDefault(0L)
            )
            else -> ApiResult.Error("定时保存失败（$code）", code)
        }
    }

    suspend fun cancelScheduledAnnouncement(id: Long): ApiResult<Unit> {
        val (code, out) = request(
            path = "/rest/v1/scheduled_announcements?id=eq.$id&status=eq.pending",
            method = "PATCH", body = JSONObject().put("status", "cancelled"),
            useAuth = true, prefer = "return=representation",
        )
        return when {
            code == 401 -> ApiResult.Unauthorized
            code in 200..299 -> {
                val updated = runCatchingRethrowCancellation {
                    org.json.JSONArray(out).length()
                }.getOrDefault(0)
                if (updated > 0) ApiResult.Success(Unit)
                else ApiResult.Error("这条定时已发布或已取消", code)
            }
            else -> ApiResult.Error("取消定时失败（$code）", code)
        }
    }

    suspend fun publishAnnouncement(rawText: String): ApiResult<String> {
        val clean = AdminDataParser.sanitizeAnnouncement(rawText)
        val payload = JSONObject()
            .put("key", "announcement")
            .put("value", clean)
        val (code, _) = request(
            path = "/rest/v1/site_config",
            method = "POST",
            body = payload,
            useAuth = true,
            prefer = "resolution=merge-duplicates",
        )
        return when {
            code == 401 -> ApiResult.Unauthorized
            code in 200..299 -> ApiResult.Success(clean)
            else -> ApiResult.Error("公告发布失败（$code）", code)
        }
    }
}
