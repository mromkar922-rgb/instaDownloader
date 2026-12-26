package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "insta_downloader_prefs")

data class UserPreferences(
  val themeMode: ThemeMode = ThemeMode.SYSTEM,
  val wifiOnly: Boolean = false,
  val autoPasteClipboard: Boolean = true,
  val defaultQuality: String = "Best Available"
)

class PreferencesRepository(private val context: Context) {
  private object Keys {
    val THEME_MODE = stringPreferencesKey("theme_mode")
    val WIFI_ONLY = booleanPreferencesKey("wifi_only")
    val AUTO_PASTE = booleanPreferencesKey("auto_paste_clipboard")
    val DEFAULT_QUALITY = stringPreferencesKey("default_quality")
  }

  val preferences: Flow<UserPreferences> =
    context.dataStore.data.map { prefs ->
      val theme =
        prefs[Keys.THEME_MODE]
          ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
          ?: ThemeMode.SYSTEM
      UserPreferences(
        themeMode = theme,
        wifiOnly = prefs[Keys.WIFI_ONLY] ?: false,
        autoPasteClipboard = prefs[Keys.AUTO_PASTE] ?: true,
        defaultQuality = prefs[Keys.DEFAULT_QUALITY] ?: "Best Available"
      )
    }

  suspend fun setThemeMode(mode: ThemeMode) {
    context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
  }

  suspend fun setWifiOnly(enabled: Boolean) {
    context.dataStore.edit { it[Keys.WIFI_ONLY] = enabled }
  }

  suspend fun setAutoPasteClipboard(enabled: Boolean) {
    context.dataStore.edit { it[Keys.AUTO_PASTE] = enabled }
  }

  suspend fun setDefaultQuality(quality: String) {
    context.dataStore.edit { it[Keys.DEFAULT_QUALITY] = quality }
  }
}
