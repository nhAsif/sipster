package org.sipster.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.sipster.R

class CompactBalanceAppWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val pendingResult = goAsync()
        scope.launch {
            try {
                appWidgetIds.forEach { id ->
                    updateWidget(context, appWidgetManager, id)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == WidgetContract.ACTION_WIDGET_REFRESH_BALANCES) {
            val pendingResult = goAsync()
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr?.getAppWidgetIds(
                ComponentName(context, CompactBalanceAppWidgetProvider::class.java),
            ) ?: intArrayOf()
            ids.forEach { id ->
                val views = RemoteViews(context.packageName, R.layout.widget_balance_compact)
                views.setTextViewText(R.id.widget_balance_compact_label, "Refreshing…")
                mgr?.partiallyUpdateAppWidget(id, views)
            }
            scope.launch {
                try {
                    if (mgr != null && ids.isNotEmpty()) {
                        ids.forEach { id -> updateWidget(context, mgr, id) }
                    }
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        WidgetConfigStore.deleteBalanceConfigs(context, appWidgetIds)
    }

    companion object {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
        ) {
            val config = WidgetConfigStore.getBalanceConfig(context, appWidgetId)
            val snapshot = WidgetDataLoader.loadBalanceSnapshot(context, config)
            val primary = snapshot.items.firstOrNull()
            val views = RemoteViews(context.packageName, R.layout.widget_balance_compact)

            if (primary != null) {
                val extraCount = (snapshot.items.size - 1).coerceAtLeast(0)
                val label = if (extraCount > 0) {
                    "${primary.sourceTitle} +$extraCount"
                } else {
                    primary.sourceTitle
                }
                views.setTextViewText(R.id.widget_balance_compact_label, label)
                views.setTextViewText(R.id.widget_balance_compact_value, primary.formattedValue)
            } else {
                views.setTextViewText(R.id.widget_balance_compact_label, "Balance")
                views.setTextViewText(R.id.widget_balance_compact_value, "—")
            }

            val openBalancePending = WidgetContract.buildOpenAppPendingIntent(
                context = context,
                action = WidgetContract.ACTION_WIDGET_OPEN_BALANCE,
                requestCode = 15000 + appWidgetId,
            )
            views.setOnClickPendingIntent(R.id.widget_balance_compact_root, openBalancePending)
            views.setOnClickPendingIntent(R.id.widget_balance_compact_content, openBalancePending)

            val refreshIntent = Intent(context, CompactBalanceAppWidgetProvider::class.java).apply {
                action = WidgetContract.ACTION_WIDGET_REFRESH_BALANCES
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            }
            val refreshPending = PendingIntent.getBroadcast(
                context,
                16000 + appWidgetId,
                refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_balance_compact_refresh, refreshPending)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
