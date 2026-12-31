package org.sipster.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Binder
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import org.sipster.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class BalanceWidgetRemoteViewsService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory {
        val appWidgetId = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        )
        return BalanceWidgetRemoteViewsFactory(applicationContext, appWidgetId)
    }
}

private class BalanceWidgetRemoteViewsFactory(
    private val context: Context,
    private val appWidgetId: Int,
) : RemoteViewsService.RemoteViewsFactory {

    private var items: List<WidgetBalanceItem> = emptyList()

    override fun onCreate() = Unit

    override fun onDataSetChanged() {
        val token = Binder.clearCallingIdentity()
        try {
            val config = WidgetConfigStore.getBalanceConfig(context, appWidgetId)
            items = WidgetDataLoader.loadBalanceSnapshot(context, config).items
        } catch (_: Throwable) {
            items = emptyList()
        } finally {
            Binder.restoreCallingIdentity(token)
        }
    }

    override fun onDestroy() {
        items = emptyList()
    }

    override fun getCount(): Int = items.size

    override fun getViewAt(position: Int): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_balance_item)
        val item = items.getOrNull(position) ?: return views

        views.setTextViewText(R.id.widget_balance_item_tag, item.shortTag)
        views.setTextViewText(R.id.widget_balance_item_title, item.sourceTitle)
        views.setTextViewText(R.id.widget_balance_item_subtitle, item.subtitle)
        views.setTextViewText(R.id.widget_balance_item_metric, item.metricBadge)
        views.setTextViewText(R.id.widget_balance_item_value, item.formattedValue)

        // Bind extra metric chips so the widget displays maximum useful info cleanly
        val hasData = item.dataText.isNotBlank()
        val hasVoice = item.voiceText.isNotBlank()
        val hasSms = item.smsText.isNotBlank()
        val hasValidity = item.validityText.isNotBlank()
        val hasPoints = item.pointsText.isNotBlank()
        val hasTime = item.updatedAtMs > 0L

        bindChip(views, R.id.widget_balance_chip_data, hasData, item.dataText)
        bindChip(views, R.id.widget_balance_chip_voice, hasVoice, item.voiceText)
        bindChip(views, R.id.widget_balance_chip_sms, hasSms, item.smsText)
        bindChip(
            views,
            R.id.widget_balance_chip_validity,
            hasValidity,
            if (item.validityText.startsWith("Exp", ignoreCase = true)) {
                item.validityText
            } else {
                "Exp ${item.validityText}"
            },
        )
        bindChip(
            views,
            R.id.widget_balance_chip_points,
            hasPoints && !item.requiresReauth,
            if (item.pointsText.contains("pt", ignoreCase = true)) {
                item.pointsText
            } else {
                "${item.pointsText} pts"
            },
        )
        bindChip(views, R.id.widget_balance_chip_reauth, item.requiresReauth, "Re-login")

        if (hasTime) {
            views.setViewVisibility(R.id.widget_balance_item_time, View.VISIBLE)
            views.setTextViewText(R.id.widget_balance_item_time, formatShortTime(item.updatedAtMs))
        } else {
            views.setViewVisibility(R.id.widget_balance_item_time, View.GONE)
        }

        val showChipsRow = hasData || hasVoice || hasSms || hasValidity || hasPoints || item.requiresReauth || hasTime
        views.setViewVisibility(
            R.id.widget_balance_item_meta_row,
            if (showChipsRow) View.VISIBLE else View.GONE,
        )

        val fillInIntent = Intent().apply {
            action = WidgetContract.ACTION_WIDGET_OPEN_BALANCE
            putExtra(WidgetContract.EXTRA_BALANCE_KEY, item.key)
        }
        views.setOnClickFillInIntent(R.id.widget_balance_item_root, fillInIntent)
        return views
    }

    private fun bindChip(views: RemoteViews, viewId: Int, visible: Boolean, text: String) {
        if (visible) {
            views.setViewVisibility(viewId, View.VISIBLE)
            views.setTextViewText(viewId, text)
        } else {
            views.setViewVisibility(viewId, View.GONE)
        }
    }

    private fun formatShortTime(tsMs: Long): String =
        SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(tsMs))

    override fun getLoadingView(): RemoteViews? = null
    override fun getViewTypeCount(): Int = 1
    override fun getItemId(position: Int): Long =
        items.getOrNull(position)?.key?.hashCode()?.toLong() ?: position.toLong()
    override fun hasStableIds(): Boolean = true
}
