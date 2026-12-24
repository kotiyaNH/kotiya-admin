package ci.kz.kotiya.admin.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/** JSONObject.optString 对 JSON null 返回字面 "null"，先判 isNull 再取。 */
private fun JSONObject.optStringOrEmpty(key: String, fallback: String = ""): String =
    if (isNull(key)) fallback else optString(key, fallback)

data class ScheduledAnnouncement(
    val id: Long,
    val text: String,
    val publishAtMillis: Long,
    val status: String = "pending",
)

data class GuestMessage(
    val id: Int,
    val name: String,
    val text: String,
    val createdAt: String,
) {
    val displayName: String
        get() = name.trim().ifEmpty { "路过的人" }

    val formattedTime: String
        get() = formatIsoTime(createdAt)
}

enum class ThemeMode(val key: String, val label: String) {
    SYSTEM("system", "跟随系统"),
    DARK("dark", "深色"),
    LIGHT("light", "浅色");

    companion object {
        fun fromKey(key: String?): ThemeMode =
            entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

enum class AdminTab(val label: String) {
    MESSAGES("留言"),
    ANNOUNCEMENT("公告"),
    DRIVE("网盘"),
    SETTINGS("设置"),
}

data class DriveFile(
    val name: String,
    val sizeBytes: Long,
    val updatedAt: String,
    /** storage 内的完整路径（如 anki/xxx.colpkg），根目录文件与 name 相同。 */
    val path: String = name,
    /** 所在桶：drive 私有桶（签名 URL 读）/ assets 公开桶（gate、头像直链）。 */
    val bucket: String = "drive",
) {
    /**
     * 受保护文件：学习同步包、头像、gate 视频，只看不删，防误删。
     * 双路径兼容：旧 anki/、avatars/ 与新 <user_id>/anki/ 都算；
     * assets 桶文件（gate/头像）一律只看不删。回收站 trash/ 不受保护，可真删清理。
     */
    val isProtected: Boolean
        get() = bucket == "assets" ||
            path.startsWith("anki/") || path.startsWith("avatars/") ||
            path.contains("/anki/") || path.contains("/avatars/") ||
            name == "gate.mp4" || name == "gate-v2.mp4" || name == "gate-v3.mp4"

    /** 是否在回收站（旧 trash/ 或新 <user_id>/trash/）。 */
    val isTrash: Boolean
        get() = path.startsWith("trash/") || path.contains("/trash/")

    val formattedSize: String
        get() = formatBytes(sizeBytes)

    val formattedTime: String
        get() = formatIsoTime(updatedAt)

    /** 可预览类型：图片 / 文本，其余为 null（不显示预览入口）。 */
    val previewKind: PreviewKind?
        get() = when (name.substringAfterLast('.', "").lowercase()) {
            "jpg", "jpeg", "png", "gif", "webp", "bmp" -> PreviewKind.IMAGE
            "txt", "md", "json", "csv", "log", "xml", "html", "htm",
            "js", "css", "kt", "java", "py", "yml", "yaml", "ini", "sh" -> PreviewKind.TEXT
            else -> null
        }

    /** 所属分类：学习/系统/回收站按路径判，媒体按扩展名，其余为普通网盘文件。 */
    val category: DriveCategory
        get() = when {
            isTrash -> DriveCategory.TRASH
            path.startsWith("anki/") || path.contains("/anki/") -> DriveCategory.STUDY
            isProtected -> DriveCategory.SYSTEM
            isMedia -> DriveCategory.MEDIA
            else -> DriveCategory.FILES
        }

    val isMedia: Boolean
        get() = name.substringAfterLast('.', "").lowercase() in MEDIA_EXTENSIONS

    /** 中文注解：文件类型 + 存放位置，列表里一眼看懂是什么、归谁。 */
    val annotation: String
        get() {
            val type = when (name.substringAfterLast('.', "").lowercase()) {
                "colpkg" -> "学习同步包"
                "jpg", "jpeg", "png", "gif", "webp", "bmp" -> "图片"
                "mp4", "mov", "webm", "mkv" -> "视频"
                "mp3", "wav", "ogg", "m4a", "flac" -> "音频"
                "txt", "md", "log" -> "文本"
                "json" -> "数据文件"
                "csv" -> "表格"
                "pdf" -> "PDF 文档"
                "zip", "rar", "7z" -> "压缩包"
                "apk" -> "安卓安装包"
                "ipa" -> "iOS 安装包"
                "mcworld", "mcstructure" -> "我的世界存档"
                else -> "文件"
            }
            val place = when {
                bucket == "assets" -> "系统公开区"
                path.contains("/files/") -> "个人网盘目录"
                path.contains("/anki/") -> "个人学习目录"
                path.contains("/trash/") -> "个人回收站"
                path.contains('/') -> "旧目录"
                else -> "旧根目录"
            }
            return "$type · $place" + if (isProtected && !isTrash) " · 已保护" else ""
        }

    companion object {
        private val MEDIA_EXTENSIONS = setOf(
            "jpg", "jpeg", "png", "gif", "webp", "bmp",
            "mp4", "mov", "webm", "mkv",
            "mp3", "wav", "ogg", "m4a", "flac",
        )
    }
}

enum class PreviewKind { IMAGE, TEXT }

/**
 * 网盘分类（与 iOS 管理后台 v2.3.2/v2.3.3 同步的分类/中文注解，
 * 界面仍保留安卓自己的液态玻璃 + 粉色分区标题，不照抄 iOS 样式）。
 * 学习/媒体/系统/回收站默认折叠，网盘文件默认展开，页面更短。
 */
enum class DriveCategory(val label: String, val note: String, val foldedByDefault: Boolean) {
    STUDY("学习同步", "牌组与复习进度，只看不删，防误删", true),
    MEDIA("媒体文件", "图片、视频、音频，点开可预览", true),
    FILES("网盘文件", "团队协作上传的普通文件，可移入回收站", false),
    SYSTEM("系统文件", "开屏视频与头像，只看不删", true),
    TRASH("回收站", "删掉先放这里，二次确认清理后才彻底删除", true),
}

/**
 * 服务端审计日志一条（admin_audit_log，只读展示，与 iOS/网页对齐）。
 * 字段与 iOS AuditEntry 一致；缺字段容错为空串，不整表失败。
 */
data class ServerAuditEntry(
    val id: Int,
    val createdAt: String,
    val actor: String,
    val action: String,
    val target: String,
    val detail: String,
) {
    val formattedTime: String
        get() = formatIsoTime(createdAt)
}

/**
 * 本地操作日志一条：只存本机（权限/删除/公告等管理操作），不上传服务端。
 * 服务端审计见 ServerAuditEntry；这份本机日志换机/清数据就没了，界面上明说。
 */
data class OperationLogEntry(
    val timeMillis: Long,
    val action: String,
    val detail: String,
    val success: Boolean = true,
) {
    val formattedTime: String
        get() = LOG_SHORT_FMT.format(Instant.ofEpochMilli(timeMillis).atZone(ZoneId.systemDefault()))

    val formattedFullTime: String
        get() = LOG_FULL_FMT.format(Instant.ofEpochMilli(timeMillis).atZone(ZoneId.systemDefault()))
}

private val LOG_SHORT_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss", Locale.CHINA)
private val LOG_FULL_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.CHINA)
private val ISO_DISPLAY_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.CHINA)
private val DAY_KEY_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)

internal fun formatBytes(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    bytes < 1024L * 1024 * 1024 -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024))
    else -> String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024 * 1024))
}

data class SiteAccount(
    val name: String,
    val avatarUpdatedAt: String = "",
    /** 头像文件大小（字节），网盘用量统计用；推断不到时为 0。 */
    val avatarSizeBytes: Long = 0L,
    /** 学习同步包 anki/<名字>.colpkg，没有则为 null。 */
    val syncPack: DriveFile? = null,
    /** 同步包元数据 anki/<名字>.meta.json，没有则为 null。 */
    val syncMeta: DriveFile? = null,
    /** 注册账号标识（admin_list_users 的 account），推断账号为空。 */
    val account: String = "",
    /** 账号类型（admin_list_users 的 kind，如 网站账号 / 管理员）。 */
    val kind: String = "",
    val isAdmin: Boolean = false,
    val createdAt: String = "",
    val lastSignInAt: String = "",
    /** 权限开关；null = 服务端还没接上（旧版 SQL 无 perm_* 字段）或推断账号。 */
    val permDrive: Boolean? = null,
    val permDriveUpload: Boolean? = null,
    val permStudy: Boolean? = null,
    /** 服务端用户 UID（id / user_id / uid 任一），用于精准归属 <uid>/files|anki/。 */
    val uid: String = "",
) {
    val hasAvatar: Boolean
        get() = avatarUpdatedAt.isNotBlank()

    val formattedAvatarTime: String
        get() = formatIsoTime(avatarUpdatedAt)

    val formattedCreatedAt: String
        get() = formatIsoTime(createdAt)

    val formattedLastSignInAt: String
        get() = if (lastSignInAt.isBlank()) "从未登录" else formatIsoTime(lastSignInAt)

    /** 是否来自注册名单（而非头像/同步包推断）。 */
    val isRegistered: Boolean
        get() = account.isNotBlank()

    /** 权限字段是否已接上服务端。 */
    val permissionsDeployed: Boolean
        get() = permDrive != null || permDriveUpload != null || permStudy != null

    fun permissionValue(perm: String): Boolean? = when (perm) {
        "drive" -> permDrive
        "drive_upload" -> permDriveUpload
        "study" -> permStudy
        else -> null
    }

    fun withPermission(perm: String, enabled: Boolean): SiteAccount = when (perm) {
        "drive" -> copy(permDrive = enabled)
        "drive_upload" -> copy(permDriveUpload = enabled)
        "study" -> copy(permStudy = enabled)
        else -> this
    }
}

sealed interface ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>
    data object Unauthorized : ApiResult<Nothing>
    data class Error(val message: String, val code: Int = -1) : ApiResult<Nothing>
}

object AdminDataParser {
    const val MAX_ANNOUNCEMENT_LENGTH = 200

    fun parseMessages(json: String): List<GuestMessage> {
        val array = JSONArray(json)
        // 单条畸形（非对象）只跳过该条，不让整表留言加载失败
        return buildList {
            for (index in 0 until array.length()) {
                val obj = array.optJSONObject(index) ?: continue
                add(
                    GuestMessage(
                        id = obj.optInt("id"),
                        name = obj.optStringOrEmpty("name", ""),
                        text = obj.optStringOrEmpty("text", ""),
                        createdAt = obj.optStringOrEmpty("created_at", ""),
                    ),
                )
            }
        }
    }

    fun parseServerAudit(json: String): List<ServerAuditEntry> {
        val array = JSONArray(json)
        return buildList {
            for (index in 0 until array.length()) {
                val obj = array.optJSONObject(index) ?: continue
                add(
                    ServerAuditEntry(
                        id = obj.optInt("id"),
                        createdAt = obj.optStringOrEmpty("created_at", ""),
                        actor = obj.optStringOrEmpty("actor", ""),
                        action = obj.optStringOrEmpty("action", ""),
                        target = obj.optStringOrEmpty("target", ""),
                        detail = obj.optStringOrEmpty("detail", ""),
                    ),
                )
            }
        }
    }

    fun parseAnnouncement(json: String): String {
        val array = JSONArray(json)
        if (array.length() == 0) return ""
        return array.optJSONObject(0)?.optStringOrEmpty("value", "") ?: ""
    }

    /** site_config 单值读取（公告等共用）。 */
    fun parseSiteConfigValue(json: String): String = parseAnnouncement(json)

    /**
     * 开屏开关 site_config.gate_enabled：与网页端一致，
     * 值不是 0/false/off/no（包括没这行）都算已启用。
     */
    fun parseGateEnabled(json: String): Boolean {
        val value = parseSiteConfigValue(json).trim().lowercase()
        return value !in setOf("0", "false", "off", "no")
    }

    /** list 结果里的文件夹名（id 为 null 的占位项，如 <user_id>/、anki/）。 */
    fun parseDriveFolders(json: String): List<String> {
        val array = JSONArray(json)
        return buildList {
            for (index in 0 until array.length()) {
                val obj = array.optJSONObject(index) ?: continue
                if (!obj.isNull("id")) continue
                val folderName = obj.optStringOrEmpty("name", "").trim()
                if (folderName.isNotBlank()) add(folderName)
            }
        }.distinct()
    }

    fun parseDriveFiles(
        json: String,
        prefix: String = "",
        bucket: String = "drive",
    ): List<DriveFile> {
        val array = JSONArray(json)
        return buildList {
            for (index in 0 until array.length()) {
                // 单条畸形（非对象）只跳过该条，不让整表文件加载失败
                val obj = array.optJSONObject(index) ?: continue
                // 文件夹占位项 id/metadata 为 null（如 avatars/），不展示、不可删
                if (obj.isNull("id")) continue
                val metadata = obj.optJSONObject("metadata")
                val fileName = obj.optStringOrEmpty("name", "")
                add(
                    DriveFile(
                        name = fileName,
                        sizeBytes = metadata?.optLong("size", 0L) ?: 0L,
                        updatedAt = obj.optStringOrEmpty("updated_at", obj.optStringOrEmpty("created_at", "")),
                        path = prefix + fileName,
                        bucket = bucket,
                    ),
                )
            }
        }.filter { it.name.isNotBlank() }
    }


    /**
     * 推断账号（补充用）：注册名单走 admin_list_users RPC；头像已切
     * assets/avatars/<名字>.jpg（兼容旧 drive/avatars/），由此补头像
     * 更新时间，RPC 未接上时也能列一部分。
     */
    fun parseAccountsFromAvatars(json: String, bucket: String = "assets"): List<SiteAccount> =
        parseDriveFiles(json, prefix = "avatars/", bucket = bucket)
            .filter { it.name.endsWith(".jpg", ignoreCase = true) }
            .map {
                SiteAccount(
                    name = it.name.dropLast(4),
                    avatarUpdatedAt = it.updatedAt,
                    avatarSizeBytes = it.sizeBytes,
                )
            }
            .filter { it.name.isNotBlank() }
            .sortedBy { it.name.lowercase() }

    /**
     * 把学习同步包并入账号推断：anki/<名字>.colpkg 与
     * anki/<名字>.meta.json（兼容 .colpkg.meta.json）按名字归属，
     * 只同步过学习数据、没设头像的账号也由此出现。
     */
    fun mergeAccountsWithSyncPacks(
        accounts: List<SiteAccount>,
        ankiFiles: List<DriveFile>,
    ): List<SiteAccount> {
        val byKey = LinkedHashMap<String, SiteAccount>()
        accounts.forEach { byKey[it.name.lowercase()] = it }
        ankiFiles.forEach { file ->
            val lower = file.name.lowercase()
            val isPack = lower.endsWith(".colpkg")
            val isMeta = lower.endsWith(".meta.json")
            if (!isPack && !isMeta) return@forEach
            val owner = when {
                lower.endsWith(".colpkg.meta.json") -> file.name.dropLast(17)
                isMeta -> file.name.dropLast(10)
                else -> file.name.dropLast(7)
            }.trim()
            if (owner.isEmpty()) return@forEach
            val key = owner.lowercase()
            val existing = byKey[key] ?: SiteAccount(name = owner)
            byKey[key] = if (isPack) {
                existing.copy(syncPack = file)
            } else {
                existing.copy(syncMeta = file)
            }
        }
        return byKey.values.sortedBy { it.name.lowercase() }
    }

    /**
     * 全部注册用户：Supabase 服务端函数 admin_list_users（配套 admin-users.sql）。
     * 字段与网页后台一致：display_name/account/kind/is_admin/created_at/
     * last_sign_in_at/perm_drive/perm_drive_upload/perm_study。
     * perm_* 缺失（旧版 SQL）时保持 null，界面明说权限还没接上。
     */
    fun parseRegisteredUsers(json: String): List<SiteAccount> {
        val array = JSONArray(json)
        return buildList {
            for (index in 0 until array.length()) {
                val obj = array.optJSONObject(index) ?: continue
                fun perm(key: String): Boolean? =
                    if (obj.has(key) && !obj.isNull(key)) obj.optBoolean(key, false) else null
                add(
                    SiteAccount(
                        name = obj.optStringOrEmpty("display_name", "").trim().ifEmpty { "未命名" },
                        account = obj.optStringOrEmpty("account", "").trim(),
                        kind = obj.optStringOrEmpty("kind", "").trim(),
                        isAdmin = obj.optBoolean("is_admin", false),
                        createdAt = obj.optStringOrEmpty("created_at", ""),
                        lastSignInAt = obj.optStringOrEmpty("last_sign_in_at", ""),
                        permDrive = perm("perm_drive"),
                        permDriveUpload = perm("perm_drive_upload"),
                        permStudy = perm("perm_study"),
                        uid = obj.optStringOrEmpty("id", "")
                            .ifBlank { obj.optStringOrEmpty("user_id", "") }
                            .ifBlank { obj.optStringOrEmpty("uid", "") }
                            .trim(),
                    ),
                )
            }
        }
    }

    /**
     * 注册名单与推断账号（头像/同步包）合并：优先按 uid，其次按名字；
     * 注册信息与权限以名单为准。
     */
    fun mergeRegisteredAccounts(
        registered: List<SiteAccount>,
        inferred: List<SiteAccount>,
    ): List<SiteAccount> {
        if (registered.isEmpty()) return inferred
        val inferredByKey = inferred.associateBy { it.name.lowercase() }
        val merged = registered.map { user ->
            val extra = (user.uid.takeIf { it.isNotBlank() }?.let { inferredByKey[it.lowercase()] })
                ?: inferredByKey[user.account.lowercase()]
                ?: inferredByKey[user.name.lowercase()]
            if (extra == null) user else user.copy(
                avatarUpdatedAt = extra.avatarUpdatedAt,
                avatarSizeBytes = extra.avatarSizeBytes,
                syncPack = extra.syncPack,
                syncMeta = extra.syncMeta,
            )
        }
        val registeredKeys = registered.flatMap {
            listOfNotNull(
                it.uid.takeIf { u -> u.isNotBlank() }?.lowercase(),
                it.account.takeIf { a -> a.isNotBlank() }?.lowercase(),
                it.name.lowercase(),
            )
        }.toSet()
        return merged + inferred.filter { it.name.lowercase() !in registeredKeys }
    }

    fun filterAccounts(accounts: List<SiteAccount>, query: String): List<SiteAccount> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return accounts
        return accounts.filter {
            it.name.contains(trimmed, ignoreCase = true) ||
                it.account.contains(trimmed, ignoreCase = true)
        }
    }

    /** 从首页 HTML 解析 kotiya-page meta 的 content。 */
    fun parsePageVersion(html: String): String? {
        val patterns = listOf(
            Regex("""<meta[^>]*name=["']kotiya-page["'][^>]*content=["']([^"']+)["']""", RegexOption.IGNORE_CASE),
            Regex("""<meta[^>]*content=["']([^"']+)["'][^>]*name=["']kotiya-page["']""", RegexOption.IGNORE_CASE),
        )
        for (pattern in patterns) {
            val value = pattern.find(html)?.groupValues?.get(1)?.trim()
            if (!value.isNullOrEmpty()) return value
        }
        return null
    }

    fun parseAccessToken(json: String): String? {
        val token = JSONObject(json).optStringOrEmpty("access_token", "").trim()
        return token.ifEmpty { null }
    }

    fun filterMessages(messages: List<GuestMessage>, query: String): List<GuestMessage> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return messages
        return messages.filter { msg ->
            msg.displayName.contains(trimmed, ignoreCase = true) ||
                msg.text.contains(trimmed, ignoreCase = true)
        }
    }

    fun sanitizeAnnouncement(input: String): String =
        input.trim().take(MAX_ANNOUNCEMENT_LENGTH)

    /**
     * 今日留言数：created_at 是服务端 UTC 时间，必须先换算到本地时区
     * 再和本地今天比；旧实现直接拿 UTC 字符串前缀比本地日期，
     * 北京时间凌晨 0~8 点的留言会被算到昨天（或把昨天的算成今天）。
     * [todayDatePrefix] 为本地 yyyy-MM-dd；解析不了的时间不计入。
     */
    fun countTodayMessages(messages: List<GuestMessage>, todayDatePrefix: String): Int {
        if (todayDatePrefix.isBlank()) return 0
        val zone = ZoneId.systemDefault()
        return messages.count { msg ->
            parseIsoInstantMillis(msg.createdAt)?.let { millis ->
                DAY_KEY_FMT.format(Instant.ofEpochMilli(millis).atZone(zone)) == todayDatePrefix
            } ?: false
        }
    }

    // ---- 本地操作日志编解码（存 SharedPreferences 的 JSON 数组字符串） ----

    const val MAX_OPERATION_LOG = 200

    // ---- 进页缓存秒开：上次成功数据落盘，进页先显示、后台再刷新 ----

    fun encodeDriveFiles(files: List<DriveFile>): String {
        val array = JSONArray()
        files.forEach { f ->
            array.put(
                JSONObject()
                    .put("name", f.name).put("size", f.sizeBytes)
                    .put("updated_at", f.updatedAt).put("path", f.path)
                    .put("bucket", f.bucket),
            )
        }
        return array.toString()
    }

    fun decodeDriveFiles(json: String?): List<DriveFile> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(json)
            buildList {
                for (i in 0 until array.length()) {
                    val o = array.optJSONObject(i) ?: continue
                    val name = o.optStringOrEmpty("name", "")
                    if (name.isBlank()) continue
                    add(
                        DriveFile(
                            name = name,
                            sizeBytes = o.optLong("size", 0L),
                            updatedAt = o.optStringOrEmpty("updated_at", ""),
                            path = o.optStringOrEmpty("path", name),
                            bucket = o.optStringOrEmpty("bucket", "drive"),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun encodeAccounts(accounts: List<SiteAccount>): String {
        val array = JSONArray()
        accounts.forEach { a ->
            array.put(
                JSONObject()
                    .put("name", a.name).put("avatar_updated_at", a.avatarUpdatedAt)
                    .put("avatar_size", a.avatarSizeBytes)
                    .put("account", a.account).put("kind", a.kind)
                    .put("is_admin", a.isAdmin)
                    .put("created_at", a.createdAt).put("last_sign_in_at", a.lastSignInAt)
                    .put("perm_drive", a.permDrive ?: JSONObject.NULL)
                    .put("perm_drive_upload", a.permDriveUpload ?: JSONObject.NULL)
                    .put("perm_study", a.permStudy ?: JSONObject.NULL)
                    .put("uid", a.uid),
            )
        }
        return array.toString()
    }

    fun decodeAccounts(json: String?): List<SiteAccount> {
        if (json.isNullOrBlank()) return emptyList()
        fun JSONObject.optBoolOrNull(key: String): Boolean? =
            if (isNull(key)) null else optBoolean(key)
        return runCatching {
            val array = JSONArray(json)
            buildList {
                for (i in 0 until array.length()) {
                    val o = array.optJSONObject(i) ?: continue
                    val name = o.optStringOrEmpty("name", "")
                    if (name.isBlank()) continue
                    add(
                        SiteAccount(
                            name = name,
                            avatarUpdatedAt = o.optStringOrEmpty("avatar_updated_at", ""),
                            avatarSizeBytes = o.optLong("avatar_size", 0L),
                            account = o.optStringOrEmpty("account", ""),
                            kind = o.optStringOrEmpty("kind", ""),
                            isAdmin = o.optBoolean("is_admin", false),
                            createdAt = o.optStringOrEmpty("created_at", ""),
                            lastSignInAt = o.optStringOrEmpty("last_sign_in_at", ""),
                            permDrive = o.optBoolOrNull("perm_drive"),
                            permDriveUpload = o.optBoolOrNull("perm_drive_upload"),
                            permStudy = o.optBoolOrNull("perm_study"),
                            uid = o.optStringOrEmpty("uid", ""),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun encodeOperationLog(entries: List<OperationLogEntry>): String {
        val array = JSONArray()
        entries.take(MAX_OPERATION_LOG).forEach { entry ->
            array.put(
                JSONObject()
                    .put("t", entry.timeMillis)
                    .put("a", entry.action)
                    .put("d", entry.detail)
                    .put("ok", entry.success),
            )
        }
        return array.toString()
    }

    fun decodeOperationLog(json: String?): List<OperationLogEntry> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(json)
            buildList {
                for (index in 0 until array.length()) {
                    val obj = array.optJSONObject(index) ?: continue
                    add(
                        OperationLogEntry(
                            timeMillis = obj.optLong("t", 0L),
                            action = obj.optStringOrEmpty("a", ""),
                            detail = obj.optStringOrEmpty("d", ""),
                            success = obj.optBoolean("ok", true),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    // ---- CSV 导出（带 BOM，Excel 打开中文不乱码；CRLF 换行） ----

    private fun csvCell(raw: String): String {
        val first = raw.trimStart(' ', '\t', '\r', '\n').firstOrNull()
        val rawFirst = raw.firstOrNull()
        val safe = if ((first != null && first in "=+-@") || rawFirst == '\t' || rawFirst == '\r') {
            "'$raw"
        } else {
            raw
        }
        return "\"" + safe.replace("\"", "\"\"") + "\""
    }

    private fun csvRow(cells: List<String>): String =
        cells.joinToString(",") { csvCell(it) }

    fun messagesCsv(messages: List<GuestMessage>): String = buildString {
        append('\uFEFF')
        append(csvRow(listOf("ID", "昵称", "留言", "时间"))).append("\r\n")
        messages.forEach { msg ->
            append(csvRow(listOf(msg.id.toString(), msg.displayName, msg.text, msg.formattedTime)))
                .append("\r\n")
        }
    }

    fun usersCsv(users: List<SiteAccount>): String = buildString {
        append('\uFEFF')
        append(
            csvRow(
                listOf(
                    "名字", "账号", "类型", "管理员", "注册时间", "最近登录",
                    "网盘进入", "网盘上传", "学习区", "有头像", "学习同步包",
                ),
            ),
        ).append("\r\n")
        fun perm(value: Boolean?): String = when (value) {
            null -> "未接上"
            true -> "是"
            false -> "否"
        }
        users.forEach { user ->
            append(
                csvRow(
                    listOf(
                        user.name,
                        user.account,
                        user.kind,
                        if (user.isAdmin) "是" else "否",
                        user.formattedCreatedAt,
                        user.formattedLastSignInAt,
                        perm(user.permDrive),
                        perm(user.permDriveUpload),
                        perm(user.permStudy),
                        if (user.hasAvatar) "是" else "否",
                        user.syncPack?.path ?: "",
                    ),
                ),
            ).append("\r\n")
        }
    }

    fun operationLogCsv(entries: List<OperationLogEntry>): String = buildString {
        append('\uFEFF')
        append(csvRow(listOf("时间", "操作", "详情", "结果"))).append("\r\n")
        entries.forEach { entry ->
            append(
                csvRow(
                    listOf(
                        entry.formattedFullTime,
                        entry.action,
                        entry.detail,
                        if (entry.success) "成功" else "失败",
                    ),
                ),
            ).append("\r\n")
        }
    }
}

/**
 * 解析服务端 ISO 时间为 epoch 毫秒。Supabase 返回带时区的时间
 * （如 2026-12-20T05:30:00+00:00 或 ...Z，可能带小数秒）；
 * 无时区标记的按 UTC 处理（服务端 timestamptz 序列化惯例）。
 * 解析不了返回 null，调用方回退原文展示、不假装换算成功。
 */
internal fun parseIsoInstantMillis(raw: String): Long? {
    val text = raw.trim()
    if (text.length < 16) return null
    val normalized = text.replace(' ', 'T')
    runCatching { return OffsetDateTime.parse(normalized).toInstant().toEpochMilli() }
    runCatching { return Instant.parse(normalized).toEpochMilli() }
    runCatching { return LocalDateTime.parse(normalized).toInstant(ZoneOffset.UTC).toEpochMilli() }
    return null
}

internal fun formatIsoTime(raw: String): String {
    val millis = parseIsoInstantMillis(raw)
        ?: return if (raw.length < 16) raw else raw.replace('T', ' ').take(16)
    return ISO_DISPLAY_FMT.format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))
}
