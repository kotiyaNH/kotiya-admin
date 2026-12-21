package ci.kz.kotiya.admin

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

/**
 * 桌面小组件：站点状态（页面版本 + 留言总数）。
 * 数据是 App 打开/刷新时写入 SharedPreferences("admin") 的快照，
 * 小组件本身不联网；点开进留言页并触发 App 刷新。
 */
class SiteStatusWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        appWidgetIds.forEach { id -> updateWidget(context, appWidgetManager, id) }
    }

    companion object {
        /**
         * 清掉小组件快照并刷新（退出登录时用）：桌面不再显示
         * 上一账号的留言数/页面版本，回到「打开 App 同步」占位。
         */
        fun clearSnapshot(context: Context) {
            // 小组件异常不能中断退出登录清理流程
            runCatching {
                context.getSharedPreferences("admin", Context.MODE_PRIVATE).edit()
                    .remove("widget_message_total")
                    .remove("widget_page_version")
                    .remove("widget_updated_at")
                    .apply()
            }
            refreshAll(context)
        }

        fun refreshAll(context: Context) {
            runCatching { refreshAllInternal(context) }
        }

        private fun refreshAllInternal(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(
                ComponentName(context, SiteStatusWidgetProvider::class.java),
            )
            if (ids.isEmpty()) return
            val intent = Intent(context, SiteStatusWidgetProvider::class.java).apply {
                action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
            }
            context.sendBroadcast(intent)
        }

        private fun updateWidget(
            context: Context,
            manager: AppWidgetManager,
            widgetId: Int,
        ) {
            // 广播接收路径：prefs 类型对不上/桌面进程异常都不能崩 App 进程
            runCatching { updateWidgetInternal(context, manager, widgetId) }
        }

        private fun updateWidgetInternal(
            context: Context,
            manager: AppWidgetManager,
            widgetId: Int,
        ) {
            val prefs = context.getSharedPreferences("admin", Context.MODE_PRIVATE)
            val total = prefs.getInt("widget_message_total", -1)
            val version = prefs.getString("widget_page_version", "") ?: ""
            val updatedAt = prefs.getString("widget_updated_at", "") ?: ""

            val views = RemoteViews(context.packageName, R.layout.widget_site_status)
            views.setTextViewText(
                R.id.widget_message_total,
                if (total >= 0) "$total 条留言" else "留言 —",
            )
            views.setTextViewText(
                R.id.widget_page_version,
                if (version.isNotBlank()) "页面 $version" else "页面版本 —",
            )
            views.setTextViewText(
                R.id.widget_updated_at,
                if (updatedAt.isNotBlank()) "更新于 $updatedAt" else "打开 App 同步",
            )

            val openIntent = Intent(context, MainActivity::class.java).apply {
                action = MainActivity.ACTION_OPEN_MESSAGES
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pending = PendingIntent.getActivity(
                context,
                widgetId,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_root, pending)
            manager.updateAppWidget(widgetId, views)
        }
    }
}
