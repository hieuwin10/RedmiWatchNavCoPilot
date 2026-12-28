package com.redmiwatch.navcopilot.data.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.redmiwatch.navcopilot.core.model.RadarSourcePreference
import com.redmiwatch.navcopilot.core.model.TravelMode
import com.redmiwatch.navcopilot.core.model.WatchCompressionPreset
import com.redmiwatch.navcopilot.core.model.WatchDisplayCustomization
import com.redmiwatch.navcopilot.core.model.WatchDisplayRotation
import com.redmiwatch.navcopilot.core.model.WatchFontProfile
import com.redmiwatch.navcopilot.core.model.WatchFontScale
import com.redmiwatch.navcopilot.core.model.WatchMapAccentStyle
import com.redmiwatch.navcopilot.core.model.WatchMapColorMode
import com.redmiwatch.navcopilot.core.model.WatchScreenDisplayMode
import com.redmiwatch.navcopilot.core.model.WatchZoomPreset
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
        private val KEY_PREFERRED_TRAVEL_MODE = stringPreferencesKey("preferred_travel_mode")
        private val KEY_HUD_THEME_PREFERENCE = stringPreferencesKey("hud_theme_preference")
        private val KEY_AUTO_PIP_COEXISTENCE = booleanPreferencesKey("auto_pip_coexistence")

        // M3 + M4 persisted preferences
        private val KEY_RADAR_SOURCE_PREF = stringPreferencesKey("radar_source_preference")
        private val KEY_WAZE_HEADLESS_LEASE = booleanPreferencesKey("waze_headless_lease_enabled")
        private val KEY_WAZE_HEADLESS_MUTE = booleanPreferencesKey("waze_headless_mute_enabled")
        private val KEY_PREFER_WAZE_BOTH_NAV = booleanPreferencesKey("prefer_waze_when_both_navigating")
        private val KEY_MANUAL_SPEEDO_WHEN_IDLE = booleanPreferencesKey("manual_speedo_when_idle")
        private val KEY_MI_FITNESS_CONFIRMED = booleanPreferencesKey("mi_fitness_confirmed")
        private val KEY_OEM_AUTOSTART_CONFIRMED = booleanPreferencesKey("oem_autostart_confirmed")
        private val KEY_WAZE_AUTO_DETECT = booleanPreferencesKey("waze_auto_detect_enabled")
        private val KEY_WAZE_WHITELIST_SET = stringSetPreferencesKey("waze_whitelist_map")

        // WatchFontProfile keys
        private val KEY_FONT_MAX_VPX = intPreferencesKey("watch_font_max_vpx")
        private val KEY_FONT_MAX_LINES = intPreferencesKey("watch_font_max_lines")
        private val KEY_FONT_BRAILLE_BLANK = booleanPreferencesKey("watch_font_braille_blank")
        private val KEY_FONT_HEAVY_BOX = booleanPreferencesKey("watch_font_heavy_box")
        private val KEY_FONT_ROUND_CORNERS = booleanPreferencesKey("watch_font_round_corners")
        private val KEY_FONT_SHADE_BLOCKS = booleanPreferencesKey("watch_font_shade_blocks")
        private val KEY_FONT_ARROW_EMOJIS = booleanPreferencesKey("watch_font_arrow_emojis")
        private val KEY_FONT_COLOR_BLOCKS = booleanPreferencesKey("watch_font_color_blocks")
        private val KEY_FONT_BLOCKED_CPS = stringPreferencesKey("watch_font_blocked_codepoints")

        // G Navigation WatchDisplayCustomization keys (Redmi Watch 5 Lite 410x502)
        private val KEY_CUST_DISPLAY_MODE = stringPreferencesKey("watch_cust_display_mode")
        private val KEY_CUST_COMPRESSION = stringPreferencesKey("watch_cust_compression_preset")
        private val KEY_CUST_LOW_MEM_KB = booleanPreferencesKey("watch_cust_low_memory_kb")
        private val KEY_CUST_FONT_SCALE = stringPreferencesKey("watch_cust_font_scale")
        private val KEY_CUST_ZOOM_PRESET = stringPreferencesKey("watch_cust_zoom_preset")
        private val KEY_CUST_ACCENT_STYLE = stringPreferencesKey("watch_cust_accent_style")
        private val KEY_CUST_BRIGHTNESS = intPreferencesKey("watch_cust_brightness_pct")
        private val KEY_CUST_VIBRATE_METERS = intPreferencesKey("watch_cust_vibrate_turn_m")
        private val KEY_CUST_SHOW_SPEED = booleanPreferencesKey("watch_cust_show_speed")
        private val KEY_CUST_SHOW_ETA = booleanPreferencesKey("watch_cust_show_eta")
        private val KEY_CUST_SHOW_CLOCK = booleanPreferencesKey("watch_cust_show_clock")
        private val KEY_CUST_SHOW_CAMERA = booleanPreferencesKey("watch_cust_show_camera")
        private val KEY_CUST_BATTERY_SAVER = booleanPreferencesKey("watch_cust_battery_saver")
        private val KEY_CUST_RAISE_WRIST = booleanPreferencesKey("watch_cust_raise_wrist")
        private val KEY_CUST_CALL_BRIDGE = booleanPreferencesKey("watch_cust_call_bridge")

        const val DEFAULT_ORIENTATION_MODE = "AUTO_FULL_4WAY"
        const val DEFAULT_AUTO_LOCK_SPEED_KMH = 15
        const val DEFAULT_SPEED_LIMIT_KMH = 50
        const val DEFAULT_HUD_THEME_PREFERENCE = "NIGHT"
    }

    /** Non-blocking O(1) cache for WatchConnectionGatekeeperImpl. */
    @Volatile
    var cachedPinnedWatchMac: String? = null
        private set

    /** Non-blocking O(1) cache for PhoneGpsSpeedometerEngine. */
    @Volatile
    var cachedSpeedLimitKmh: Int = DEFAULT_SPEED_LIMIT_KMH
        private set

    @Volatile
    var cachedWazeAutoDetectEnabled: Boolean = true
        private set

    @Volatile
    var cachedWazeWhitelistMap: Map<String, String> = mapOf("com.waze" to "FULL_WAZE")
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
            ?: WatchMapColorMode.FULL_COLOR_RASTER_410X502
    }

    val watchDisplayRotation: Flow<WatchDisplayRotation> = context.navCoPilotDataStore.data.map { prefs ->
        val raw = prefs[KEY_WATCH_DISPLAY_ROTATION]
        WatchDisplayRotation.entries.firstOrNull { it.name == raw }
            ?: WatchDisplayRotation.DEG_0
    }

    val configuredSpeedLimitKmh: Flow<Int> = context.navCoPilotDataStore.data.map { prefs ->
        val limit = prefs[KEY_CONFIGURED_SPEED_LIMIT_KMH] ?: DEFAULT_SPEED_LIMIT_KMH
        cachedSpeedLimitKmh = limit
        limit
    }

    val preferredTravelMode: Flow<TravelMode> = context.navCoPilotDataStore.data.map { prefs ->
        val raw = prefs[KEY_PREFERRED_TRAVEL_MODE]
        TravelMode.entries.firstOrNull { it.name == raw } ?: TravelMode.TWO_WHEELER
    }

    val hudThemePreference: Flow<String> = context.navCoPilotDataStore.data.map { prefs ->
        prefs[KEY_HUD_THEME_PREFERENCE] ?: DEFAULT_HUD_THEME_PREFERENCE
    }

    val autoPipCoexistence: Flow<Boolean> = context.navCoPilotDataStore.data.map { prefs ->
        prefs[KEY_AUTO_PIP_COEXISTENCE] ?: true
    }

    val radarSourcePreference: Flow<RadarSourcePreference> = context.navCoPilotDataStore.data.map { prefs ->
        val raw = prefs[KEY_RADAR_SOURCE_PREF]
        RadarSourcePreference.entries.firstOrNull { it.name == raw } ?: RadarSourcePreference.AUTO
    }

    val wazeHeadlessLeaseEnabled: Flow<Boolean> = context.navCoPilotDataStore.data.map { prefs ->
        prefs[KEY_WAZE_HEADLESS_LEASE] ?: false
    }

    val wazeHeadlessMuteEnabled: Flow<Boolean> = context.navCoPilotDataStore.data.map { prefs ->
        prefs[KEY_WAZE_HEADLESS_MUTE] ?: true
    }

    val preferWazeWhenBothNavigating: Flow<Boolean> = context.navCoPilotDataStore.data.map { prefs ->
        prefs[KEY_PREFER_WAZE_BOTH_NAV] ?: false
    }

    val manualSpeedoWhenIdle: Flow<Boolean> = context.navCoPilotDataStore.data.map { prefs ->
        prefs[KEY_MANUAL_SPEEDO_WHEN_IDLE] ?: false
    }

    val miFitnessConfirmed: Flow<Boolean> = context.navCoPilotDataStore.data.map { prefs ->
        prefs[KEY_MI_FITNESS_CONFIRMED] ?: false
    }

    val oemAutostartConfirmed: Flow<Boolean> = context.navCoPilotDataStore.data.map { prefs ->
        prefs[KEY_OEM_AUTOSTART_CONFIRMED] ?: false
    }

    val wazeAutoDetectEnabled: Flow<Boolean> = context.navCoPilotDataStore.data.map { prefs ->
        val enabled = prefs[KEY_WAZE_AUTO_DETECT] ?: true
        cachedWazeAutoDetectEnabled = enabled
        enabled
    }

    val wazeWhitelistMap: Flow<Map<String, String>> = context.navCoPilotDataStore.data.map { prefs ->
        val set = prefs[KEY_WAZE_WHITELIST_SET]
        val map = if (set == null) {
            mapOf(
                "com.waze" to "FULL_WAZE",
                "com.chisadin.wazemod" to "FULL_WAZE",
                "com.chisadin.linhtinh" to "FULL_WAZE"
            )
        } else {
            set.mapNotNull { entry ->
                val idx = entry.indexOf('=')
                if (idx <= 0 || idx >= entry.lastIndex) null
                else entry.substring(0, idx) to entry.substring(idx + 1)
            }.toMap()
        }
        cachedWazeWhitelistMap = map
        map
    }

    val watchFontProfile: Flow<WatchFontProfile> = context.navCoPilotDataStore.data.map { prefs ->
        val blocked = prefs[KEY_FONT_BLOCKED_CPS]
            ?.split(',')
            ?.mapNotNull { it.trim().toIntOrNull() }
            ?.toSet()
            .orEmpty()
        WatchFontProfile(
            maxLineVirtualPx = prefs[KEY_FONT_MAX_VPX] ?: 348,
            maxBodyLines = prefs[KEY_FONT_MAX_LINES] ?: 8,
            supportBrailleBlank = prefs[KEY_FONT_BRAILLE_BLANK] ?: true,
            supportHeavyBoxDrawing = prefs[KEY_FONT_HEAVY_BOX] ?: true,
            supportRoundCorners = prefs[KEY_FONT_ROUND_CORNERS] ?: true,
            supportShadeBlocks = prefs[KEY_FONT_SHADE_BLOCKS] ?: true,
            supportArrowEmojis = prefs[KEY_FONT_ARROW_EMOJIS] ?: true,
            supportColorBlockEmojis = prefs[KEY_FONT_COLOR_BLOCKS] ?: true,
            blockedCodepoints = blocked
        )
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
        val clamped = limitKmh.coerceIn(10, 160)
        cachedSpeedLimitKmh = clamped
        context.navCoPilotDataStore.edit { prefs ->
            prefs[KEY_CONFIGURED_SPEED_LIMIT_KMH] = clamped
        }
    }

    suspend fun setPreferredTravelMode(mode: TravelMode) {
        context.navCoPilotDataStore.edit { prefs ->
            prefs[KEY_PREFERRED_TRAVEL_MODE] = mode.name
        }
    }

    suspend fun setHudThemePreference(pref: String) {
        val normalized = when (pref.uppercase()) {
            "AUTO", "DAY", "NIGHT" -> pref.uppercase()
            else -> DEFAULT_HUD_THEME_PREFERENCE
        }
        context.navCoPilotDataStore.edit { prefs ->
            prefs[KEY_HUD_THEME_PREFERENCE] = normalized
        }
    }

    suspend fun setAutoPipCoexistence(enabled: Boolean) {
        context.navCoPilotDataStore.edit { prefs ->
            prefs[KEY_AUTO_PIP_COEXISTENCE] = enabled
        }
    }

    suspend fun setRadarSourcePreference(pref: RadarSourcePreference) {
        context.navCoPilotDataStore.edit { prefs ->
            prefs[KEY_RADAR_SOURCE_PREF] = pref.name
        }
    }

    suspend fun setWazeHeadlessLeaseEnabled(enabled: Boolean) {
        context.navCoPilotDataStore.edit { prefs ->
            prefs[KEY_WAZE_HEADLESS_LEASE] = enabled
        }
    }

    suspend fun setWazeHeadlessMuteEnabled(enabled: Boolean) {
        context.navCoPilotDataStore.edit { prefs ->
            prefs[KEY_WAZE_HEADLESS_MUTE] = enabled
        }
    }

    suspend fun setPreferWazeWhenBothNavigating(enabled: Boolean) {
        context.navCoPilotDataStore.edit { prefs ->
            prefs[KEY_PREFER_WAZE_BOTH_NAV] = enabled
        }
    }

    suspend fun setManualSpeedoWhenIdle(enabled: Boolean) {
        context.navCoPilotDataStore.edit { prefs ->
            prefs[KEY_MANUAL_SPEEDO_WHEN_IDLE] = enabled
        }
    }

    suspend fun setMiFitnessConfirmed(confirmed: Boolean) {
        context.navCoPilotDataStore.edit { prefs ->
            prefs[KEY_MI_FITNESS_CONFIRMED] = confirmed
        }
    }

    suspend fun setOemAutostartConfirmed(confirmed: Boolean) {
        context.navCoPilotDataStore.edit { prefs ->
            prefs[KEY_OEM_AUTOSTART_CONFIRMED] = confirmed
        }
    }

    suspend fun setWazeAutoDetectEnabled(enabled: Boolean) {
        cachedWazeAutoDetectEnabled = enabled
        context.navCoPilotDataStore.edit { prefs ->
            prefs[KEY_WAZE_AUTO_DETECT] = enabled
        }
    }

    suspend fun setWazeWhitelistEntry(packageName: String, trustModeName: String) {
        val updated = cachedWazeWhitelistMap.toMutableMap().apply { put(packageName, trustModeName) }
        cachedWazeWhitelistMap = updated
        context.navCoPilotDataStore.edit { prefs ->
            prefs[KEY_WAZE_WHITELIST_SET] = updated.entries.map { "${it.key}=${it.value}" }.toSet()
        }
    }

    suspend fun setWatchFontProfile(profile: WatchFontProfile) {
        context.navCoPilotDataStore.edit { prefs ->
            prefs[KEY_FONT_MAX_VPX] = profile.maxLineVirtualPx.coerceIn(220, 400)
            prefs[KEY_FONT_MAX_LINES] = profile.maxBodyLines.coerceIn(4, 10)
            prefs[KEY_FONT_BRAILLE_BLANK] = profile.supportBrailleBlank
            prefs[KEY_FONT_HEAVY_BOX] = profile.supportHeavyBoxDrawing
            prefs[KEY_FONT_ROUND_CORNERS] = profile.supportRoundCorners
            prefs[KEY_FONT_SHADE_BLOCKS] = profile.supportShadeBlocks
            prefs[KEY_FONT_ARROW_EMOJIS] = profile.supportArrowEmojis
            prefs[KEY_FONT_COLOR_BLOCKS] = profile.supportColorBlockEmojis
            prefs[KEY_FONT_BLOCKED_CPS] = profile.blockedCodepoints.joinToString(",")
        }
    }

    val watchDisplayCustomization: Flow<WatchDisplayCustomization> = context.navCoPilotDataStore.data.map { prefs ->
        WatchDisplayCustomization(
            displayMode = WatchScreenDisplayMode.entries.firstOrNull { it.name == prefs[KEY_CUST_DISPLAY_MODE] }
                ?: WatchScreenDisplayMode.MAP_MINI_410X502,
            compressionPreset = WatchCompressionPreset.entries.firstOrNull { it.name == prefs[KEY_CUST_COMPRESSION] }
                ?: WatchCompressionPreset.BALANCED_KB_32,
            lowMemoryKbMode = prefs[KEY_CUST_LOW_MEM_KB] ?: true,
            fontScale = WatchFontScale.entries.firstOrNull { it.name == prefs[KEY_CUST_FONT_SCALE] }
                ?: WatchFontScale.STANDARD,
            zoomPreset = WatchZoomPreset.entries.firstOrNull { it.name == prefs[KEY_CUST_ZOOM_PRESET] }
                ?: WatchZoomPreset.AUTO_DYNAMIC,
            accentStyle = WatchMapAccentStyle.entries.firstOrNull { it.name == prefs[KEY_CUST_ACCENT_STYLE] }
                ?: WatchMapAccentStyle.GNAVI_EMERALD,
            brightnessPercent = (prefs[KEY_CUST_BRIGHTNESS] ?: 85).coerceIn(40, 100),
            vibrateBeforeTurnMeters = (prefs[KEY_CUST_VIBRATE_METERS] ?: 200).coerceIn(50, 500),
            showSpeedOnWatch = prefs[KEY_CUST_SHOW_SPEED] ?: true,
            showEtaOnWatch = prefs[KEY_CUST_SHOW_ETA] ?: true,
            showClockOnWatch = prefs[KEY_CUST_SHOW_CLOCK] ?: true,
            showCameraAlertsOnWatch = prefs[KEY_CUST_SHOW_CAMERA] ?: true,
            batterySaverMode = prefs[KEY_CUST_BATTERY_SAVER] ?: false,
            raiseWristForNav = prefs[KEY_CUST_RAISE_WRIST] ?: true,
            callBridgeNotifications = prefs[KEY_CUST_CALL_BRIDGE] ?: false
        )
    }

    suspend fun setWatchDisplayCustomization(config: WatchDisplayCustomization) {
        context.navCoPilotDataStore.edit { prefs ->
            prefs[KEY_CUST_DISPLAY_MODE] = config.displayMode.name
            prefs[KEY_CUST_COMPRESSION] = config.compressionPreset.name
            prefs[KEY_CUST_LOW_MEM_KB] = config.lowMemoryKbMode
            prefs[KEY_CUST_FONT_SCALE] = config.fontScale.name
            prefs[KEY_CUST_ZOOM_PRESET] = config.zoomPreset.name
            prefs[KEY_CUST_ACCENT_STYLE] = config.accentStyle.name
            prefs[KEY_CUST_BRIGHTNESS] = config.brightnessPercent.coerceIn(40, 100)
            prefs[KEY_CUST_VIBRATE_METERS] = config.vibrateBeforeTurnMeters.coerceIn(50, 500)
            prefs[KEY_CUST_SHOW_SPEED] = config.showSpeedOnWatch
            prefs[KEY_CUST_SHOW_ETA] = config.showEtaOnWatch
            prefs[KEY_CUST_SHOW_CLOCK] = config.showClockOnWatch
            prefs[KEY_CUST_SHOW_CAMERA] = config.showCameraAlertsOnWatch
            prefs[KEY_CUST_BATTERY_SAVER] = config.batterySaverMode
            prefs[KEY_CUST_RAISE_WRIST] = config.raiseWristForNav
            prefs[KEY_CUST_CALL_BRIDGE] = config.callBridgeNotifications
        }
    }
}
