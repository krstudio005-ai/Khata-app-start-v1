package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.khataPrefsDataStore by preferencesDataStore(name = "khata_stock_prefs")

data class LocalAppPrefs(
    val themeMode: String = "SYSTEM",
    val accentPreset: String = "EMERALD",
    val customAccentHex: String = "",
    val densityMode: String = "COMFORTABLE",
    val onboardingSeen: Boolean = false,
    val lastBusinessId: String = ""
)

class LocalPreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_PRESET = stringPreferencesKey("accent_preset")
        val CUSTOM_ACCENT_HEX = stringPreferencesKey("custom_accent_hex")
        val DENSITY_MODE = stringPreferencesKey("density_mode")
        val ONBOARDING_SEEN = booleanPreferencesKey("onboarding_seen")
        val LAST_BUSINESS_ID = stringPreferencesKey("last_business_id")
    }

    val prefsFlow: Flow<LocalAppPrefs> = context.khataPrefsDataStore.data.map { p ->
        LocalAppPrefs(
            themeMode = p[Keys.THEME_MODE] ?: "SYSTEM",
            accentPreset = p[Keys.ACCENT_PRESET] ?: "EMERALD",
            customAccentHex = p[Keys.CUSTOM_ACCENT_HEX] ?: "",
            densityMode = p[Keys.DENSITY_MODE] ?: "COMFORTABLE",
            onboardingSeen = p[Keys.ONBOARDING_SEEN] ?: false,
            lastBusinessId = p[Keys.LAST_BUSINESS_ID] ?: ""
        )
    }

    suspend fun setAppearance(
        themeMode: String? = null,
        accentPreset: String? = null,
        customAccentHex: String? = null,
        densityMode: String? = null
    ) {
        context.khataPrefsDataStore.edit { p ->
            themeMode?.let { p[Keys.THEME_MODE] = it }
            accentPreset?.let { p[Keys.ACCENT_PRESET] = it }
            customAccentHex?.let { p[Keys.CUSTOM_ACCENT_HEX] = it }
            densityMode?.let { p[Keys.DENSITY_MODE] = it }
        }
    }

    suspend fun setOnboardingSeen(seen: Boolean) {
        context.khataPrefsDataStore.edit { p -> p[Keys.ONBOARDING_SEEN] = seen }
    }

    suspend fun setLastBusinessId(businessId: String) {
        context.khataPrefsDataStore.edit { p -> p[Keys.LAST_BUSINESS_ID] = businessId }
    }
}
