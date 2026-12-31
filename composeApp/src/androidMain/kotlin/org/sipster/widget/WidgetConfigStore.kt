package org.sipster.widget

import android.content.Context
import android.content.SharedPreferences
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class CustomContactWidgetConfig(
    val appWidgetId: Int,
    val name: String,
    val phoneNumber: String,
    val photoUri: String = "",
    val lineId: String = "",
    val lineLabel: String = "",
)

@Serializable
data class BalanceWidgetConfig(
    val appWidgetId: Int,
    val selectedKeys: List<String> = emptyList(),
    val useAllSources: Boolean = true,
    val showSimBalances: Boolean = true,
) {
    val selectedKeySet: Set<String>
        get() = selectedKeys.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
}

data class WidgetBalanceItem(
    val key: String,
    val shortTag: String,
    val sourceTitle: String,
    val subtitle: String,
    val metricBadge: String,
    val formattedValue: String,
    val isMain: Boolean = true,
    val isSim: Boolean = false,
    val updatedAtMs: Long = 0L,
    val dataText: String = "",
    val voiceText: String = "",
    val smsText: String = "",
    val validityText: String = "",
    val pointsText: String = "",
    val requiresReauth: Boolean = false,
    val numericAmount: Double? = null,
)

object WidgetConfigStore {
    private const val PREFS_NAME = "sipster_widget_configs"
    private const val KEY_CUSTOM_PREFIX = "custom_contact_"
    private const val KEY_BALANCE_PREFIX = "balance_cfg_"

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun saveCustomContactConfig(context: Context, config: CustomContactWidgetConfig) {
        prefs(context).edit()
            .putString("$KEY_CUSTOM_PREFIX${config.appWidgetId}", encodeCustomContactConfig(config))
            .apply()
    }

    fun getCustomContactConfig(context: Context, appWidgetId: Int): CustomContactWidgetConfig? {
        val raw = prefs(context).getString("$KEY_CUSTOM_PREFIX$appWidgetId", null) ?: return null
        return decodeCustomContactConfig(raw, appWidgetId)
    }

    fun deleteCustomContactConfigs(context: Context, appWidgetIds: IntArray) {
        if (appWidgetIds.isEmpty()) return
        val editor = prefs(context).edit()
        appWidgetIds.forEach { editor.remove("$KEY_CUSTOM_PREFIX$it") }
        editor.apply()
    }

    fun saveBalanceConfig(context: Context, config: BalanceWidgetConfig) {
        val normalized = config.copy(
            selectedKeys = config.selectedKeySet.sorted(),
        )
        prefs(context).edit()
            .putString("$KEY_BALANCE_PREFIX${normalized.appWidgetId}", encodeBalanceConfig(normalized))
            .apply()
    }

    fun getBalanceConfig(context: Context, appWidgetId: Int): BalanceWidgetConfig? {
        val raw = prefs(context).getString("$KEY_BALANCE_PREFIX$appWidgetId", null) ?: return null
        return decodeBalanceConfig(raw, appWidgetId)
    }

    fun deleteBalanceConfigs(context: Context, appWidgetIds: IntArray) {
        if (appWidgetIds.isEmpty()) return
        val editor = prefs(context).edit()
        appWidgetIds.forEach { editor.remove("$KEY_BALANCE_PREFIX$it") }
        editor.apply()
    }

    internal fun encodeCustomContactConfig(config: CustomContactWidgetConfig): String =
        json.encodeToString(config)

    internal fun decodeCustomContactConfig(raw: String, fallbackId: Int): CustomContactWidgetConfig? =
        runCatching {
            val parsed = json.decodeFromString<CustomContactWidgetConfig>(raw)
            if (parsed.phoneNumber.isBlank()) return null
            if (parsed.appWidgetId == 0) parsed.copy(appWidgetId = fallbackId) else parsed
        }.getOrNull()

    internal fun encodeBalanceConfig(config: BalanceWidgetConfig): String =
        json.encodeToString(config)

    internal fun decodeBalanceConfig(raw: String, fallbackId: Int): BalanceWidgetConfig? =
        runCatching {
            val parsed = json.decodeFromString<BalanceWidgetConfig>(raw)
            parsed.copy(
                appWidgetId = if (parsed.appWidgetId == 0) fallbackId else parsed.appWidgetId,
                selectedKeys = parsed.selectedKeys.map { it.trim() }.filter { it.isNotEmpty() }.distinct().sorted(),
            )
        }.getOrNull()

    internal fun filterBalanceItemsForWidget(
        allItems: List<WidgetBalanceItem>,
        config: BalanceWidgetConfig?,
    ): List<WidgetBalanceItem> {
        if (allItems.isEmpty()) return emptyList()
        val scoped = if (config != null && !config.showSimBalances) {
            allItems.filterNot { it.isSim }
        } else {
            allItems
        }
        if (scoped.isEmpty()) return emptyList()
        if (config == null || config.useAllSources || config.selectedKeySet.isEmpty()) {
            return scoped
        }
        val selected = scoped.filter { it.key in config.selectedKeySet }
        return selected.ifEmpty { scoped.filter { it.isMain }.ifEmpty { scoped } }
    }
}
