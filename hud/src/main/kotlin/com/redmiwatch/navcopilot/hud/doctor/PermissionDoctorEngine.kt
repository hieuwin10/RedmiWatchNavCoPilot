package com.redmiwatch.navcopilot.hud.doctor

import androidx.compose.runtime.Immutable
import com.redmiwatch.navcopilot.core.model.WazeDataApiConnectionState
import com.redmiwatch.navcopilot.core.model.WazeDataApiStatus

enum class CheckStatus { PASS, WARN, BLOCKED, MANUAL_CONFIRM, NOT_APPLICABLE }

@Immutable
data class DoctorCheckItem(
    val id: String,
    val titleVi: String,
    val whyNeededVi: String,
    val status: CheckStatus,
    val mandatory: Boolean,
    val detailText: String,
    val actionLabel: String,
    val secondaryActionLabel: String? = null
)

@Immutable
data class DoctorEnvironmentSnapshot(
    val sdkInt: Int,
    val manufacturer: String,
    val model: String,
    val hasBtConnectPermission: Boolean,
    val isWatchConnectedOrBonded: Boolean,
    val hasFineLocationPermission: Boolean,
    val isGpsEnabled: Boolean,
    val hasPostNotificationsPermission: Boolean,
    val hasRecordAudioPermission: Boolean,
    val isNotificationListenerEnabled: Boolean,
    val isMiFitnessConfirmed: Boolean,
    val isIgnoringBatteryOptimizations: Boolean,
    val isOemAutostartConfirmed: Boolean,
    val isCallRedirectionAvailable: Boolean,
    val isCallRedirectionHeld: Boolean,
    val wazeApiStatus: WazeDataApiStatus,
    val isHealthConnectAvailable: Boolean = false,
    val hasHealthConnectPermissions: Boolean = false
)

@Immutable
data class DoctorReport(
    val items: List<DoctorCheckItem>,
    val passedCount: Int,
    val totalApplicableCount: Int,
    val readinessLevel: ReadinessLevel,
    val showRestrictedSettingsGuide: Boolean
) {
    enum class ReadinessLevel(val labelVi: String) {
        READY_ROAD("🟢 Sẵn sàng đi đường"),
        READY_LAB("🟡 Sẵn sàng chạy Lab"),
        BLOCKED("🔴 Cần cấp quyền bắt buộc")
    }
}

/**
 * Pure-JVM Permission Doctor evaluator checking BT, GPS, Notifications, NLS/MediaSession,
 * Mi Fitness, Battery, OEM Autostart, Waze Mod / WYN Data API, CallRedirection (M5),
 * and Health Connect SiFli GNSS (M6).
 */
object PermissionDoctorEngine {

    const val CHECK_BT = "bt_watch"
    const val CHECK_LOCATION = "location_gps"
    const val CHECK_NOTIF_AUDIO = "post_notif_audio"
    const val CHECK_NLS = "notification_listener"
    const val CHECK_MI_FITNESS = "mi_fitness_confirm"
    const val CHECK_BATTERY = "battery_ignore_opt"
    const val CHECK_AUTOSTART = "oem_autostart"
    const val CHECK_WAZE_API = "waze_mod_wyn_api"
    const val CHECK_CALL_REDIRECT = "call_redirection_m5"
    const val CHECK_HEALTH_CONNECT = "health_connect_gnss"

    fun evaluate(env: DoctorEnvironmentSnapshot): DoctorReport {
        val isXiaomiFamily = env.manufacturer.lowercase().let {
            it.contains("xiaomi") || it.contains("redmi") || it.contains("poco")
        }

        val items = listOf(
            DoctorCheckItem(
                id = CHECK_BT,
                titleVi = "Bluetooth & Redmi Watch 5 Lite",
                whyNeededVi = "Cổng 0% pin chờ chỉ bật FGS khi đồng hồ kết nối BT.",
                status = when {
                    !env.hasBtConnectPermission -> CheckStatus.BLOCKED
                    env.isWatchConnectedOrBonded -> CheckStatus.PASS
                    else -> CheckStatus.WARN
                },
                mandatory = true,
                detailText = when {
                    !env.hasBtConnectPermission -> "Chưa cấp quyền BLUETOOTH_CONNECT"
                    env.isWatchConnectedOrBonded -> "Đã tìm thấy Redmi Watch 5 Lite"
                    else -> "Đã cấp quyền, chưa thấy kết nối đồng hồ"
                },
                actionLabel = "Cài đặt BT"
            ),
            DoctorCheckItem(
                id = CHECK_LOCATION,
                titleVi = "Vị trí chính xác & GPS",
                whyNeededVi = "Đo tốc độ GPS thực tế khi đi GMaps thuần hoặc không có WYN/Waze.",
                status = when {
                    !env.hasFineLocationPermission -> CheckStatus.BLOCKED
                    env.isGpsEnabled -> CheckStatus.PASS
                    else -> CheckStatus.WARN
                },
                mandatory = true,
                detailText = when {
                    !env.hasFineLocationPermission -> "Chưa cấp ACCESS_FINE_LOCATION"
                    env.isGpsEnabled -> "GPS đang bật"
                    else -> "GPS đang tắt"
                },
                actionLabel = "Mở GPS"
            ),
            DoctorCheckItem(
                id = CHECK_NOTIF_AUDIO,
                titleVi = "Thông báo (API 33+) & Micro (M5)",
                whyNeededVi = "POST_NOTIFICATIONS bắt buộc để đẩy thẻ sang Mi Fitness.",
                status = when {
                    !env.hasPostNotificationsPermission -> CheckStatus.BLOCKED
                    !env.hasRecordAudioPermission -> CheckStatus.WARN
                    else -> CheckStatus.PASS
                },
                mandatory = true,
                detailText = "Thông báo: ${if (env.hasPostNotificationsPermission) "OK" else "Thiếu"} • Micro: ${if (env.hasRecordAudioPermission) "OK" else "Chưa cấp (cần cho M5)"}",
                actionLabel = "Xin quyền"
            ),
            DoctorCheckItem(
                id = CHECK_NLS,
                titleVi = "Cầu nối thông báo & MediaSession",
                whyNeededVi = "Đọc Google Maps, Waze fallback, Gemini & điều khiển nhạc (0 AccessibilityService).",
                status = if (env.isNotificationListenerEnabled) CheckStatus.PASS else CheckStatus.BLOCKED,
                mandatory = true,
                detailText = if (env.isNotificationListenerEnabled) "Đã bật MultiAppNotificationBridgeService" else "Chưa bật Notification Access",
                actionLabel = "Bật NLS",
                secondaryActionLabel = if (env.sdkInt >= 33 && !env.isNotificationListenerEnabled) "App Info" else null
            ),
            DoctorCheckItem(
                id = CHECK_MI_FITNESS,
                titleVi = "Mi Fitness → Thông báo ứng dụng",
                whyNeededVi = "Bật 'RedmiWatch Nav CoPilot' & TẮT 'Chỉ nhận khi khóa màn hình'.",
                status = if (env.isMiFitnessConfirmed) CheckStatus.PASS else CheckStatus.MANUAL_CONFIRM,
                mandatory = true,
                detailText = if (env.isMiFitnessConfirmed) "Đã xác nhận thấy thẻ thông báo gọn trên đồng hồ" else "Bấm test thẻ để xác nhận",
                actionLabel = "Mở Mi Fitness",
                secondaryActionLabel = if (env.isMiFitnessConfirmed) "Đặt lại" else "Đã thấy thẻ"
            ),
            DoctorCheckItem(
                id = CHECK_BATTERY,
                titleVi = "Pin không hạn chế (Ignore Doze)",
                whyNeededVi = "Tránh Android/HyperOS đóng băng cầu nối khi tắt màn hình bỏ túi.",
                status = if (env.isIgnoringBatteryOptimizations) CheckStatus.PASS else CheckStatus.WARN,
                mandatory = true,
                detailText = if (env.isIgnoringBatteryOptimizations) "Đã miễn tối ưu pin" else "Đang bị tối ưu pin",
                actionLabel = "Mở Pin"
            ),
            DoctorCheckItem(
                id = CHECK_AUTOSTART,
                titleVi = "Tự khởi chạy OEM (Autostart)",
                whyNeededVi = "Quan trọng trên Xiaomi HyperOS / OPPO / Vivo để giữ kết nối khi khóa máy.",
                status = when {
                    !isXiaomiFamily && env.isOemAutostartConfirmed -> CheckStatus.PASS
                    env.isOemAutostartConfirmed -> CheckStatus.PASS
                    isXiaomiFamily -> CheckStatus.MANUAL_CONFIRM
                    else -> CheckStatus.WARN
                },
                mandatory = isXiaomiFamily,
                detailText = "Thiết bị: ${env.manufacturer} ${env.model}",
                actionLabel = "Mở Autostart",
                secondaryActionLabel = if (env.isOemAutostartConfirmed) "Đặt lại" else "Đã bật"
            ),
            DoctorCheckItem(
                id = CHECK_WAZE_API,
                titleVi = "Waze Mod / WYN Data API (AIDL)",
                whyNeededVi = "Lấy giới hạn tốc độ, camera phạt nguội, làn đường, avg_zone không cần notification.",
                status = when (env.wazeApiStatus.connectionState) {
                    WazeDataApiConnectionState.CONNECTED_PASSIVE,
                    WazeDataApiConnectionState.CONNECTED_HEADLESS_LEASE -> CheckStatus.PASS
                    WazeDataApiConnectionState.CONSENT_REQUIRED -> CheckStatus.WARN
                    WazeDataApiConnectionState.BINDING -> CheckStatus.WARN
                    WazeDataApiConnectionState.UNAVAILABLE ->
                        if (env.wazeApiStatus.availablePackages.isEmpty()) CheckStatus.NOT_APPLICABLE else CheckStatus.WARN
                    WazeDataApiConnectionState.DISCONNECTED ->
                        if (env.wazeApiStatus.availablePackages.isNotEmpty()) CheckStatus.WARN else CheckStatus.NOT_APPLICABLE
                },
                mandatory = false,
                detailText = buildWazeDetailText(env.wazeApiStatus),
                actionLabel = if (env.wazeApiStatus.consentPackageNeeded != null) "Cấp quyền" else "Quét API"
            ),
            DoctorCheckItem(
                id = CHECK_CALL_REDIRECT,
                titleVi = "Danh bạ *999 Gemini (M5 tùy chọn)",
                whyNeededVi = "Chặn 0ms cuộc gọi ảo từ đồng hồ để mở Mic Gemini cổ tay (M5).",
                status = when {
                    !env.isCallRedirectionAvailable -> CheckStatus.NOT_APPLICABLE
                    env.isCallRedirectionHeld -> CheckStatus.PASS
                    else -> CheckStatus.WARN
                },
                mandatory = false,
                detailText = when {
                    !env.isCallRedirectionAvailable -> "Không khả dụng (tablet Wi-Fi); dùng MediaSession ở M5"
                    env.isCallRedirectionHeld -> "Đã giữ ROLE_CALL_REDIRECTION"
                    else -> "Chưa cấp (có thể bật ở M5)"
                },
                actionLabel = "Kiểm tra"
            ),
            DoctorCheckItem(
                id = CHECK_HEALTH_CONNECT,
                titleVi = "Health Connect (SiFli 5-GNSS)",
                whyNeededVi = "Đồng bộ lộ trình chạy bộ/đạp xe độc lập từ Redmi Watch 5 Lite qua Mi Fitness (hoặc nhập file .gpx).",
                status = when {
                    !env.isHealthConnectAvailable -> CheckStatus.NOT_APPLICABLE
                    env.hasHealthConnectPermissions -> CheckStatus.PASS
                    else -> CheckStatus.WARN
                },
                mandatory = false,
                detailText = when {
                    !env.isHealthConnectAvailable -> "Chưa cài Health Connect (vẫn nhập được file .gpx)"
                    env.hasHealthConnectPermissions -> "Đã cấp quyền READ_EXERCISE & READ_EXERCISE_ROUTES"
                    else -> "Sẵn sàng — chưa cấp quyền đọc bài tập"
                },
                actionLabel = if (env.hasHealthConnectPermissions) "Đồng bộ" else "Cấp quyền"
            )
        )

        val applicable = items.filter { it.status != CheckStatus.NOT_APPLICABLE }
        val passed = applicable.count { it.status == CheckStatus.PASS }
        val anyMandatoryBlocked = items.any { it.mandatory && it.status == CheckStatus.BLOCKED }
        val allMandatoryPassed = items.filter { it.mandatory }.all { it.status == CheckStatus.PASS }

        val level = when {
            allMandatoryPassed -> DoctorReport.ReadinessLevel.READY_ROAD
            anyMandatoryBlocked -> DoctorReport.ReadinessLevel.BLOCKED
            else -> DoctorReport.ReadinessLevel.READY_LAB
        }

        return DoctorReport(
            items = items,
            passedCount = passed,
            totalApplicableCount = applicable.size,
            readinessLevel = level,
            showRestrictedSettingsGuide = env.sdkInt >= 33 && !env.isNotificationListenerEnabled
        )
    }

    private fun buildWazeDetailText(status: WazeDataApiStatus): String {
        val avail = status.availablePackages.joinToString(", ").ifBlank { "chưa cài Waze Mod/WYN" }
        val active = status.activePackage?.let { " | Đang nối: $it" }.orEmpty()
        val lease = status.startupState.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
        val wynExp = if (status.isWynExpired) " [WYN hết hạn 15s]" else ""
        return "Phát hiện: $avail$active$lease$wynExp"
    }

    fun exportAnonymizedJson(env: DoctorEnvironmentSnapshot, report: DoctorReport): String {
        val pkgsJson = env.wazeApiStatus.availablePackages.joinToString(",") { "\"$it\"" }
        return """
        {
          "sdk": ${env.sdkInt},
          "manufacturer": "${jsonSafe(env.manufacturer)}",
          "model": "${jsonSafe(env.model)}",
          "score": "${report.passedCount}/${report.totalApplicableCount}",
          "readiness": "${report.readinessLevel.name}",
          "bt_connect": ${env.hasBtConnectPermission},
          "watch_detected": ${env.isWatchConnectedOrBonded},
          "fine_location": ${env.hasFineLocationPermission},
          "gps_enabled": ${env.isGpsEnabled},
          "post_notifications": ${env.hasPostNotificationsPermission},
          "nls_enabled": ${env.isNotificationListenerEnabled},
          "mi_fitness_confirmed": ${env.isMiFitnessConfirmed},
          "ignoring_battery_opt": ${env.isIgnoringBatteryOptimizations},
          "oem_autostart_confirmed": ${env.isOemAutostartConfirmed},
          "waze_api_state": "${env.wazeApiStatus.connectionState.name}",
          "waze_api_active_pkg": "${env.wazeApiStatus.activePackage.orEmpty()}",
          "waze_api_startup_state": "${env.wazeApiStatus.startupState}",
          "waze_api_available": [$pkgsJson],
          "health_connect_available": ${env.isHealthConnectAvailable},
          "health_connect_granted": ${env.hasHealthConnectPermissions},
          "accessibility_service": false,
          "system_alert_window": false
        }
        """.trimIndent()
    }

    private fun jsonSafe(raw: String): String = raw.replace("\\", "\\\\").replace("\"", "\\\"")
}
