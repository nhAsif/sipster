package org.sipster.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.sipster.R

object AppWidgetUpdater {

    private const val TAG = "AppWidgetUpdater"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun refreshAllWidgets(context: Context) {
        val appCtx = context.applicationContext
        val mgr = AppWidgetManager.getInstance(appCtx) ?: return
        scope.launch {
            runCatching {
                refreshBalanceWidgetsInternal(appCtx, mgr)
                refreshFavoritesWidgetsInternal(appCtx, mgr)
                refreshCustomContactWidgetsInternal(appCtx, mgr)
                refreshQuickActionsWidgetsInternal(appCtx, mgr)
            }.onFailure { t ->
                Log.w(TAG, "Failed refreshing widgets: ${t.message}")
            }
        }
    }

    fun refreshBalanceWidgets(context: Context) {
        val appCtx = context.applicationContext
        val mgr = AppWidgetManager.getInstance(appCtx) ?: return
        scope.launch {
            runCatching { refreshBalanceWidgetsInternal(appCtx, mgr) }
                .onFailure { t -> Log.w(TAG, "Failed refreshing balance widgets: ${t.message}") }
        }
    }

    fun refreshBalanceWidget(context: Context, appWidgetId: Int) {
        val appCtx = context.applicationContext
        val mgr = AppWidgetManager.getInstance(appCtx) ?: return
        scope.launch {
            runCatching {
                val info = mgr.getAppWidgetInfo(appWidgetId)
                if (info?.provider?.className == CompactBalanceAppWidgetProvider::class.java.name) {
                    CompactBalanceAppWidgetProvider.updateWidget(appCtx, mgr, appWidgetId)
                } else {
                    BalanceAppWidgetProvider.updateWidget(appCtx, mgr, appWidgetId)
                }
            }.onFailure { t -> Log.w(TAG, "Failed refreshing balance widget $appWidgetId: ${t.message}") }
        }
    }

    fun refreshFavoritesWidgets(context: Context) {
        val appCtx = context.applicationContext
        val mgr = AppWidgetManager.getInstance(appCtx) ?: return
        scope.launch {
            runCatching { refreshFavoritesWidgetsInternal(appCtx, mgr) }
                .onFailure { t -> Log.w(TAG, "Failed refreshing favorites widgets: ${t.message}") }
        }
    }

    fun refreshCustomContactWidget(context: Context, appWidgetId: Int) {
        val appCtx = context.applicationContext
        val mgr = AppWidgetManager.getInstance(appCtx) ?: return
        scope.launch {
            runCatching {
                CustomContactAppWidgetProvider.updateWidget(appCtx, mgr, appWidgetId)
            }.onFailure { t -> Log.w(TAG, "Failed refreshing contact widget $appWidgetId: ${t.message}") }
        }
    }

    fun refreshQuickActionsWidgets(context: Context) {
        val appCtx = context.applicationContext
        val mgr = AppWidgetManager.getInstance(appCtx) ?: return
        scope.launch {
            runCatching { refreshQuickActionsWidgetsInternal(appCtx, mgr) }
                .onFailure { t -> Log.w(TAG, "Failed refreshing quick actions widgets: ${t.message}") }
        }
    }

    private fun refreshBalanceWidgetsInternal(context: Context, mgr: AppWidgetManager) {
        val ids = mgr.getAppWidgetIds(ComponentName(context, BalanceAppWidgetProvider::class.java))
        if (ids.isNotEmpty()) {
            ids.forEach { id ->
                BalanceAppWidgetProvider.updateWidget(context, mgr, id)
            }
        }
        val compactIds = mgr.getAppWidgetIds(ComponentName(context, CompactBalanceAppWidgetProvider::class.java))
        if (compactIds.isNotEmpty()) {
            compactIds.forEach { id ->
                CompactBalanceAppWidgetProvider.updateWidget(context, mgr, id)
            }
        }
    }

    private fun refreshFavoritesWidgetsInternal(context: Context, mgr: AppWidgetManager) {
        val ids = mgr.getAppWidgetIds(ComponentName(context, FavoritesAppWidgetProvider::class.java))
        if (ids.isEmpty()) return
        ids.forEach { id ->
            FavoritesAppWidgetProvider.updateWidget(context, mgr, id)
        }
        mgr.notifyAppWidgetViewDataChanged(ids, R.id.widget_favorites_list)
    }

    private fun refreshCustomContactWidgetsInternal(context: Context, mgr: AppWidgetManager) {
        val ids = mgr.getAppWidgetIds(ComponentName(context, CustomContactAppWidgetProvider::class.java))
        if (ids.isEmpty()) return
        ids.forEach { id ->
            CustomContactAppWidgetProvider.updateWidget(context, mgr, id)
        }
    }

    private fun refreshQuickActionsWidgetsInternal(context: Context, mgr: AppWidgetManager) {
        val ids = mgr.getAppWidgetIds(ComponentName(context, QuickActionsAppWidgetProvider::class.java))
        if (ids.isEmpty()) return
        val summary = WidgetDataLoader.loadQuickActionsSummary(context)
        ids.forEach { id ->
            QuickActionsAppWidgetProvider.updateWidgetWithSummary(context, mgr, id, summary)
        }
    }
}
