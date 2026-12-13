package com.pixelisland.app.core.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.islandDataStore: DataStore<Preferences> by preferencesDataStore(name = "island_settings")

/** Zapis i odczyt [IslandSettings]. Wartości są przycinane do dozwolonych zakresów. */
class SettingsRepository(context: Context) {

    private val dataStore: DataStore<Preferences> = context.applicationContext.islandDataStore

    val settings: Flow<IslandSettings> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { preferences -> preferences.toSettings() }
        .distinctUntilChanged()

    suspend fun setEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.ENABLED] = enabled }
    }

    suspend fun setCollapsedWidthDp(value: Int) {
        dataStore.edit { it[Keys.WIDTH] = value.coerceIn(IslandSettings.WIDTH_RANGE_DP) }
    }

    suspend fun setCollapsedHeightDp(value: Int) {
        dataStore.edit { it[Keys.HEIGHT] = value.coerceIn(IslandSettings.HEIGHT_RANGE_DP) }
    }

    suspend fun setVerticalOffsetDp(value: Int) {
        dataStore.edit { it[Keys.OFFSET] = value.coerceIn(IslandSettings.OFFSET_RANGE_DP) }
    }

    /** Przywraca domyślny wygląd i położenie (nie zmienia przełącznika widoczności). */
    suspend fun resetAppearance() {
        dataStore.edit { preferences ->
            preferences.remove(Keys.WIDTH)
            preferences.remove(Keys.HEIGHT)
            preferences.remove(Keys.OFFSET)
        }
    }

    private object Keys {
        val ENABLED = booleanPreferencesKey("enabled")
        val WIDTH = intPreferencesKey("collapsed_width_dp")
        val HEIGHT = intPreferencesKey("collapsed_height_dp")
        val OFFSET = intPreferencesKey("vertical_offset_dp")
    }

    private fun Preferences.toSettings() = IslandSettings(
        enabled = this[Keys.ENABLED] ?: IslandSettings.DEFAULT_ENABLED,
        collapsedWidthDp = (this[Keys.WIDTH] ?: IslandSettings.DEFAULT_WIDTH_DP)
            .coerceIn(IslandSettings.WIDTH_RANGE_DP),
        collapsedHeightDp = (this[Keys.HEIGHT] ?: IslandSettings.DEFAULT_HEIGHT_DP)
            .coerceIn(IslandSettings.HEIGHT_RANGE_DP),
        verticalOffsetDp = (this[Keys.OFFSET] ?: IslandSettings.DEFAULT_OFFSET_DP)
            .coerceIn(IslandSettings.OFFSET_RANGE_DP),
    )
}
