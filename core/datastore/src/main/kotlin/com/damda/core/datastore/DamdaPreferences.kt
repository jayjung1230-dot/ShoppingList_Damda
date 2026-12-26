package com.damda.core.datastore

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.damda.core.model.AppThemeMode
import com.damda.core.model.SyncIntervalHours
import com.damda.core.model.SyncSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.damdaDataStore by preferencesDataStore(name = "damda_settings")

class DamdaPreferences(private val context: Context) {

    private object Keys {
        val SYNC_INTERVAL_HOURS = longPreferencesKey("sync_interval_hours")
        val WIFI_ONLY = booleanPreferencesKey("wifi_only")
        val NOTIFY_TARGET_REACHED = booleanPreferencesKey("notify_target_reached")
        val NOTIFY_PRICE_DROP = booleanPreferencesKey("notify_price_drop")
        val NOTIFY_DISCONTINUED = booleanPreferencesKey("notify_discontinued")
        val NOTIFY_DELIBERATION = booleanPreferencesKey("notify_deliberation")
        val LAST_AUTO_SYNC_DATE = stringPreferencesKey("last_auto_sync_date")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val REMOTE_RULES_URL = stringPreferencesKey("remote_rules_url")
        val MONTHLY_BUDGET_LIMIT = longPreferencesKey("monthly_budget_limit")
    }

    val settingsFlow: Flow<SyncSettings> = context.damdaDataStore.data.map { prefs ->
        val hours = prefs[Keys.SYNC_INTERVAL_HOURS] ?: SyncIntervalHours.DAILY.hours
        val interval = SyncIntervalHours.entries.firstOrNull { it.hours == hours }
            ?: SyncIntervalHours.DAILY
        val themeMode = prefs[Keys.THEME_MODE]?.let {
            runCatching { AppThemeMode.valueOf(it) }.getOrNull()
        } ?: AppThemeMode.SYSTEM
        SyncSettings(
            interval = interval,
            wifiOnly = prefs[Keys.WIFI_ONLY] ?: false,
            notifyTargetReached = prefs[Keys.NOTIFY_TARGET_REACHED] ?: true,
            notifyPriceDrop = prefs[Keys.NOTIFY_PRICE_DROP] ?: true,
            notifyDiscontinued = prefs[Keys.NOTIFY_DISCONTINUED] ?: true,
            notifyDeliberation = prefs[Keys.NOTIFY_DELIBERATION] ?: true,
            lastAutoSyncDate = prefs[Keys.LAST_AUTO_SYNC_DATE],
            themeMode = themeMode,
            remoteRulesUrl = prefs[Keys.REMOTE_RULES_URL].orEmpty(),
            monthlyBudgetLimit = prefs[Keys.MONTHLY_BUDGET_LIMIT] ?: 0L,
        )
    }

    suspend fun getCurrentSettings(): SyncSettings = settingsFlow.first()

    suspend fun updateSyncInterval(interval: SyncIntervalHours) {
        context.damdaDataStore.edit { it[Keys.SYNC_INTERVAL_HOURS] = interval.hours }
    }

    suspend fun updateWifiOnly(wifiOnly: Boolean) {
        context.damdaDataStore.edit { it[Keys.WIFI_ONLY] = wifiOnly }
    }

    suspend fun updateNotifyTargetReached(enabled: Boolean) {
        context.damdaDataStore.edit { it[Keys.NOTIFY_TARGET_REACHED] = enabled }
    }

    suspend fun updateNotifyPriceDrop(enabled: Boolean) {
        context.damdaDataStore.edit { it[Keys.NOTIFY_PRICE_DROP] = enabled }
    }

    suspend fun updateNotifyDiscontinued(enabled: Boolean) {
        context.damdaDataStore.edit { it[Keys.NOTIFY_DISCONTINUED] = enabled }
    }

    suspend fun updateNotifyDeliberation(enabled: Boolean) {
        context.damdaDataStore.edit { it[Keys.NOTIFY_DELIBERATION] = enabled }
    }

    suspend fun updateLastAutoSyncDate(isoDate: String) {
        context.damdaDataStore.edit { it[Keys.LAST_AUTO_SYNC_DATE] = isoDate }
    }

    suspend fun updateThemeMode(mode: AppThemeMode) {
        context.damdaDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun updateRemoteRulesUrl(url: String) {
        context.damdaDataStore.edit { it[Keys.REMOTE_RULES_URL] = url.trim() }
    }

    suspend fun updateMonthlyBudgetLimit(amount: Long) {
        context.damdaDataStore.edit { it[Keys.MONTHLY_BUDGET_LIMIT] = amount.coerceAtLeast(0L) }
    }
}
