package com.redmiwatch.navcopilot.data.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.redmiwatch.navcopilot.core.model.WatchDisplayRotation
import com.redmiwatch.navcopilot.core.model.WatchMapColorMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.navCoPilotDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "nav_copilot_user_settings"
)

class UserSettingsDataStore(private val context: Context) {

    companion object {
        private val KEY_PINNED_WATCH_MAC = stringPreferencesKey("pinned_watch_mac_address")
        private val KEY_ORIENTATION_MODE = stringPreferencesKey("orientation_mode_name")
        private val KEY_FORCE_SENSOR_HUD = booleanPreferencesKey("force_sensor_when_hud_active")
        private val KEY_AUTO_LOCK_SPEED_KMH = intPreferencesKey("auto_lock_above_speed_kmh")
        private val KEY_WATCH_MAP_COLOR_MODE = stringPreferencesKey("watch_map_color_mode")
        private val KEY_WATCH_DISPLAY_ROTATION = stringPreferencesKey("watch_display_rotation")
        private val KEY_CONFIGURED_SPEED_LIMIT_KMH = intPreferencesKey("configured_speed_limit_kmh")

        const val DEFAULT_ORIENTATION_MODE = "AUTO_FULL_4WAY"
        const val DEFAULT_AUTO_LOCK_SPEED_KMH = 15
        const val DEFAULT_SPEED_LIMIT_KMH = 50
    }

    /** Non-blocking O(1) cache for WatchConnectionGatekeeperImpl. */
    @Volatile
    var cachedPinnedWatchMac: String? = null
        private set

    val pinnedWatchMacAddress: Flow<String?> = context.navCoPilotDataStore.data.map { prefs ->
        val mac = prefs[KEY_PINNED_WATCH_MAC]?.takeIf { it.isNotBlank() }
        cachedPinnedWatchMac = mac
        mac
    }

    val orientationModeName: Flow<String> = context.navCoPilotDataStore.data.map { prefs ->
        prefs[KEY_ORIENTATION_MODE] ?: DEFAULT_ORIENTATION_MODE
    }

    val forceSensorWhenHudActive: Flow<Boolean> = context.navCoPilotDataStore.data.map { prefs ->
        prefs[KEY_FORCE_SENSOR_HUD] ?: false
    }

    val autoLockAboveSpeedKmh: Flow<Int> = context.navCoPilotDataStore.data.map { prefs ->
        prefs[KEY_AUTO_LOCK_SPEED_KMH] ?: DEFAULT_AUTO_LOCK_SPEED_KMH
    }

    val watchMapColorMode: Flow<WatchMapColorMode> = context.navCoPilotDataStore.data.map { prefs ->
        val raw = prefs[KEY_WATCH_MAP_COLOR_MODE]
        WatchMapColorMode.entries.firstOrNull { it.name == raw }
            ?: WatchMapColorMode.CHROMATIC_EMOJI_GNAVI
    }

    val watchDisplayRotation: Flow<WatchDisplayRotation> = context.navCoPilotDataStore.data.map { prefs ->
        val raw = prefs[KEY_WATCH_DISPLAY_ROTATION]
        WatchDisplayRotation.entries.firstOrNull { it.name == raw }
            ?: WatchDisplayRotation.DEG_0
    }

    val configuredSpeedLimitKmh: Flow<Int> = context.navCoPilotDataStore.data.map { prefs ->
        prefs[KEY_CONFIGURED_SPEED_LIMIT_KMH] ?: DEFAULT_SPEED_LIMIT_KMH
    }

    suspend fun setPinnedWatchMacAddress(mac: String?) {
        val normalized = mac?.trim()?.takeIf { it.isNotBlank() }
        cachedPinnedWatchMac = normalized
        context.navCoPilotDataStore.edit { prefs ->
            if (normalized == null) {
                prefs.remove(KEY_PINNED_WATCH_MAC)
            } else {
                prefs[KEY_PINNED_WATCH_MAC] = normalized
            }
        }
    }

    suspend fun setOrientationModeName(modeName: String) {
        context.navCoPilotDataStore.edit { prefs ->
            prefs[KEY_ORIENTATION_MODE] = modeName
        }
    }

    suspend fun setForceSensorWhenHudActive(enabled: Boolean) {
        context.navCoPilotDataStore.edit { prefs ->
            prefs[KEY_FORCE_SENSOR_HUD] = enabled
        }
    }

    suspend fun setAutoLockAboveSpeedKmh(speedKmh: Int) {
        context.navCoPilotDataStore.edit { prefs ->
            prefs[KEY_AUTO_LOCK_SPEED_KMH] = speedKmh.coerceAtLeast(0)
        }
    }

    suspend fun setWatchMapColorMode(mode: WatchMapColorMode) {
        context.navCoPilotDataStore.edit { prefs ->
            prefs[KEY_WATCH_MAP_COLOR_MODE] = mode.name
        }
    }

    suspend fun setWatchDisplayRotation(rotation: WatchDisplayRotation) {
        context.navCoPilotDataStore.edit { prefs ->
            prefs[KEY_WATCH_DISPLAY_ROTATION] = rotation.name
        }
    }

    suspend fun setConfiguredSpeedLimitKmh(limitKmh: Int) {
        context.navCoPilotDataStore.edit { prefs ->
            prefs[KEY_CONFIGURED_SPEED_LIMIT_KMH] = limitKmh.coerceIn(10, 160)
        }
    }
}
