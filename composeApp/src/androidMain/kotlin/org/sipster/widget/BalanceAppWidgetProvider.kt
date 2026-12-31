package org.sipster.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.sipster.MainActivity
import org.sipster.R

class BalanceAppWidgetProvider : AppWidgetProvider() {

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
                ComponentName(context, BalanceAppWidgetProvider::class.java),
            ) ?: intArrayOf()
            ids.forEach { id ->
                val views = RemoteViews(context.packageName, R.layout.widget_balance)
                views.setTextViewText(R.id.widget_balance_updated, "Refreshing…")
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

        private data class TileIds(
            val card: Int,
            val tag: Int,
            val title: Int,
            val value: Int,
            val meta: Int,
        )

        private val tileIds = listOf(
            TileIds(R.id.widget_bal_card_0, R.id.widget_bal_tag_0, R.id.widget_bal_title_0, R.id.widget_bal_value_0, R.id.widget_bal_meta_0),
            TileIds(R.id.widget_bal_card_1, R.id.widget_bal_tag_1, R.id.widget_bal_title_1, R.id.widget_bal_value_1, R.id.widget_bal_meta_1),
            TileIds(R.id.widget_bal_card_2, R.id.widget_bal_tag_2, R.id.widget_bal_title_2, R.id.widget_bal_value_2, R.id.widget_bal_meta_2),
            TileIds(R.id.widget_bal_card_3, R.id.widget_bal_tag_3, R.id.widget_bal_title_3, R.id.widget_bal_value_3, R.id.widget_bal_meta_3),
            TileIds(R.id.widget_bal_card_4, R.id.widget_bal_tag_4, R.id.widget_bal_title_4, R.id.widget_bal_value_4, R.id.widget_bal_meta_4),
            TileIds(R.id.widget_bal_card_5, R.id.widget_bal_tag_5, R.id.widget_bal_title_5, R.id.widget_bal_value_5, R.id.widget_bal_meta_5),
        )

        private val rowIds = listOf(
            R.id.widget_bal_row_1,
            R.id.widget_bal_row_2,
            R.id.widget_bal_row_3,
        )

        fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
        ) {
            val config = WidgetConfigStore.getBalanceConfig(context, appWidgetId)
            val snapshot = WidgetDataLoader.loadBalanceSnapshot(context, config)
            val items = snapshot.items.take(tileIds.size)
            val views = RemoteViews(context.packageName, R.layout.widget_balance)

            views.setTextViewText(R.id.widget_balance_updated, snapshot.formattedUpdatedAt)

            val openBalancePending = WidgetContract.buildOpenAppPendingIntent(
                context = context,
                action = WidgetContract.ACTION_WIDGET_OPEN_BALANCE,
                requestCode = 2000 + appWidgetId,
            )
            views.setOnClickPendingIntent(R.id.widget_balance_header, openBalancePending)
            views.setOnClickPendingIntent(R.id.widget_balance_empty, openBalancePending)

            if (items.isEmpty()) {
                views.setViewVisibility(R.id.widget_balance_grid, View.GONE)
                views.setViewVisibility(R.id.widget_balance_empty, View.VISIBLE)
            } else {
                views.setViewVisibility(R.id.widget_balance_grid, View.VISIBLE)
                views.setViewVisibility(R.id.widget_balance_empty, View.GONE)

                rowIds.forEachIndexed { rowIndex, rowId ->
                    val hasRowItems = items.size > rowIndex * 2
                    views.setViewVisibility(rowId, if (hasRowItems) View.VISIBLE else View.GONE)
                }

                tileIds.forEachIndexed { index, ids ->
                    val item = items.getOrNull(index)
                    if (item == null) {
                        views.setViewVisibility(ids.card, View.GONE)
                        return@forEachIndexed
                    }
                    views.setViewVisibility(ids.card, View.VISIBLE)
                    views.setTextViewText(ids.tag, item.shortTag)
                    views.setTextViewText(ids.title, item.sourceTitle)
                    views.setTextViewText(ids.value, item.formattedValue)

                    val metaText = buildCompactMeta(item)
                    if (metaText.isNotEmpty()) {
                        views.setViewVisibility(ids.meta, View.VISIBLE)
                        views.setTextViewText(ids.meta, metaText)
                    } else {
                        views.setViewVisibility(ids.meta, View.GONE)
                    }

                    val tilePending = PendingIntent.getActivity(
                        context,
                        5000 + appWidgetId * 10 + index,
                        Intent(context, MainActivity::class.java).apply {
                            action = WidgetContract.ACTION_WIDGET_OPEN_BALANCE
                            putExtra(WidgetContract.EXTRA_BALANCE_KEY, item.key)
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                                Intent.FLAG_ACTIVITY_SINGLE_TOP
                        },
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    )
                    views.setOnClickPendingIntent(ids.card, tilePending)
                }
            }

            val configIntent = Intent(context, BalanceWidgetConfigActivity::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val configPending = PendingIntent.getActivity(
                context,
                3000 + appWidgetId,
                configIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_balance_config_btn, configPending)

            val refreshIntent = Intent(context, BalanceAppWidgetProvider::class.java).apply {
                action = WidgetContract.ACTION_WIDGET_REFRESH_BALANCES
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            }
            val refreshPending = PendingIntent.getBroadcast(
                context,
                4000 + appWidgetId,
                refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_refresh_button, refreshPending)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }

        private fun buildCompactMeta(item: WidgetBalanceItem): String {
            val parts = buildList {
                if (item.requiresReauth) add("Re-login")
                if (item.dataText.isNotBlank()) add(item.dataText)
                if (item.voiceText.isNotBlank()) add(item.voiceText)
                if (item.smsText.isNotBlank()) add(item.smsText)
                if (item.validityText.isNotBlank()) {
                    add(
                        if (item.validityText.startsWith("Exp", ignoreCase = true)) {
                            item.validityText
                        } else {
                            "Exp ${item.validityText}"
                        },
                    )
                }
                if (item.pointsText.isNotBlank() && size < 2) {
                    add(if (item.pointsText.contains("pt", ignoreCase = true)) item.pointsText else "${item.pointsText} pts")
                }
            }
            if (parts.isNotEmpty()) return parts.joinToString(" · ")
            return item.subtitle.trim()
        }
    }
}
