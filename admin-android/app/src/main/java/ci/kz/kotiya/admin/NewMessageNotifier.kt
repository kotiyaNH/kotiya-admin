package ci.kz.kotiya.admin

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build

/**
 * 新留言通知。检查时机：打开 App / 手动刷新 / App 在前台时每 5 分钟轮询一次
 * （不加 WorkManager 依赖，所以 App 被杀掉后不会后台推送，打开时补报）。
 */
object NewMessageNotifier {
    private const val CHANNEL_ID = "new_messages"
    private const val NOTIFICATION_ID = 1001

    fun hasPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    }

    /**
     * 当前是否真的能弹通知：运行时权限 + 系统通知总开关 + 渠道未被关。
     * 只查运行时权限会漏掉用户在系统设置里关通知/关渠道的情况，
     * 界面开关会与实际状态脱节，所以轮询与开启时都查这个。
     */
    fun canNotify(context: Context): Boolean = runCatching {
        // 系统通知服务异常时按不能通知处理，不让轮询/界面同步崩溃
        canNotifyInternal(context)
    }.getOrDefault(false)

    private fun canNotifyInternal(context: Context): Boolean {
        if (!hasPermission(context)) return false
        val manager = context.getSystemService(NotificationManager::class.java)
            ?: return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
            !manager.areNotificationsEnabled()
        ) {
            return false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = manager.getNotificationChannel(CHANNEL_ID)
            if (channel != null &&
                channel.importance == NotificationManager.IMPORTANCE_NONE
            ) {
                return false
            }
        }
        return true
    }

    /** 撤下已弹出的新留言通知（退出登录/关闭通知时用）。 */
    fun cancel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        runCatching { manager.cancel(NOTIFICATION_ID) }
    }

    /**
     * 弹新留言通知，返回是否真的弹出了。调用方只在返回 true 后推进
     * 已见基线；失败保留基线，避免新留言被静默吞掉。
     */
    fun notify(context: Context, newCount: Int, latestName: String): Boolean =
        // 建渠道/PendingIntent/构建通知任一步异常都算没弹出，
        // 调用方保留基线稍后补报，不崩也不吞新留言
        runCatching { notifyInternal(context, newCount, latestName) }
            .getOrDefault(false)

    private fun notifyInternal(context: Context, newCount: Int, latestName: String): Boolean {
        if (newCount <= 0 || !canNotify(context)) return false
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "新留言",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply { description = "网站留言板有新留言时提醒" }
            manager.createNotificationChannel(channel)
        }
        val intent = Intent(context, MainActivity::class.java).apply {
            action = MainActivity.ACTION_OPEN_MESSAGES
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val title = if (newCount == 1) "有新留言" else "有 $newCount 条新留言"
        val text = if (latestName.isNotBlank()) {
            "最新一条来自 $latestName，点开看留言板"
        } else {
            "点开看留言板"
        }
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            android.app.Notification.Builder(context, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            android.app.Notification.Builder(context)
        }
        val notification = builder
            .setSmallIcon(R.drawable.ic_chat)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        return runCatching { manager.notify(NOTIFICATION_ID, notification) }.isSuccess
    }
}
