package com.redmiwatch.navcopilot.hud.orientation

import android.app.Activity
import android.content.pm.ActivityInfo
import android.os.Build
import android.view.Surface
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@Immutable
enum class OrientationMode(
    val shortLabel: String,
    val degreesLabel: String,
    val descriptionVi: String,
    val activityInfoValue: Int
) {
    AUTO_FULL_4WAY(
        shortLabel = "AUTO 4W",
        degreesLabel = "4 hướng",
        descriptionVi = "Xoay tự do 0°/90°/180°/270° theo hệ thống",
        activityInfoValue = ActivityInfo.SCREEN_ORIENTATION_FULL_USER
    ),
    AUTO_FORCE_SENSOR(
        shortLabel = "SENSOR",
        degreesLabel = "Cảm biến",
        descriptionVi = "Ép xoay 4 hướng bất chấp khóa xoay hệ thống",
        activityInfoValue = ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
    ),
    LOCK_PORTRAIT_0(
        shortLabel = "0°",
        degreesLabel = "0° Dọc",
        descriptionVi = "Khóa dọc chuẩn (USB ở dưới)",
        activityInfoValue = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    ),
    LOCK_LANDSCAPE_90(
        shortLabel = "90°",
        degreesLabel = "90° Ngang",
        descriptionVi = "Khóa ngang trái (USB bên phải)",
        activityInfoValue = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
    ),
    LOCK_REVERSE_PORTRAIT_180(
        shortLabel = "180°",
        degreesLabel = "180° Ngược",
        descriptionVi = "Khóa dọc ngược (USB hướng lên trên)",
        activityInfoValue = ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT
    ),
    LOCK_REVERSE_LANDSCAPE_270(
        shortLabel = "270°",
        degreesLabel = "270° Ngang",
        descriptionVi = "Khóa ngang phải (USB bên trái)",
        activityInfoValue = ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
    );

    fun nextCycle(): OrientationMode = when (this) {
        AUTO_FULL_4WAY, AUTO_FORCE_SENSOR -> LOCK_PORTRAIT_0
        LOCK_PORTRAIT_0 -> LOCK_LANDSCAPE_90
        LOCK_LANDSCAPE_90 -> LOCK_REVERSE_PORTRAIT_180
        LOCK_REVERSE_PORTRAIT_180 -> LOCK_REVERSE_LANDSCAPE_270
        LOCK_REVERSE_LANDSCAPE_270 -> AUTO_FULL_4WAY
    }

    companion object {
        fun fromNameOrDefault(name: String?): OrientationMode =
            entries.firstOrNull { it.name == name } ?: AUTO_FULL_4WAY
    }
}

@Immutable
data class OrientationUiState(
    val selectedMode: OrientationMode = OrientationMode.AUTO_FULL_4WAY,
    val forceSensorWhenHudActive: Boolean = false,
    val autoLockAboveSpeedKmh: Int = 15,
    val isSpeedLocked: Boolean = false,
    val isQuickLocked: Boolean = false,
    val currentSurfaceRotation: Int = Surface.ROTATION_0,
    val lockedDegreesSnapshot: Int? = null,
    val lastFeedbackMessage: String? = null
) {
    val activeAngleLabel: String
        get() = when (currentSurfaceRotation) {
            Surface.ROTATION_0 -> "0°"
            Surface.ROTATION_90 -> "90°"
            Surface.ROTATION_180 -> "180°"
            Surface.ROTATION_270 -> "270°"
            else -> "0°"
        }
}

interface OrientationApplier {
    fun applyRequestedOrientation(activityInfoValue: Int)
    fun currentSurfaceRotation(): Int
}

class ActivityOrientationApplier(
    private val activity: Activity
) : OrientationApplier {

    override fun applyRequestedOrientation(activityInfoValue: Int) {
        if (activity.requestedOrientation != activityInfoValue) {
            activity.requestedOrientation = activityInfoValue
        }
    }

    override fun currentSurfaceRotation(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            activity.display?.rotation ?: Surface.ROTATION_0
        } else {
            @Suppress("DEPRECATION")
            activity.windowManager.defaultDisplay?.rotation ?: Surface.ROTATION_0
        }
}

class OrientationController(
    private val persistMode: suspend (OrientationMode) -> Unit,
    private val persistForceSensor: suspend (Boolean) -> Unit = {},
    private val persistAutoLockSpeedKmh: suspend (Int) -> Unit = {}
) {
    private val _state = MutableStateFlow(OrientationUiState())
    val state: StateFlow<OrientationUiState> = _state.asStateFlow()

    fun hydrateSettings(
        mode: OrientationMode,
        forceSensor: Boolean,
        autoLockSpeedKmh: Int,
        applier: OrientationApplier? = null
    ) {
        _state.value = _state.value.copy(
            selectedMode = mode,
            forceSensorWhenHudActive = forceSensor,
            autoLockAboveSpeedKmh = autoLockSpeedKmh.coerceAtLeast(0),
            currentSurfaceRotation = applier?.currentSurfaceRotation()
                ?: _state.value.currentSurfaceRotation
        )
        if (applier != null) {
            applyTo(applier)
        }
    }

    fun applyTo(activity: Activity) {
        applyTo(ActivityOrientationApplier(activity))
    }

    fun applyTo(applier: OrientationApplier) {
        val st = _state.value
        val targetInfo = when {
            st.isQuickLocked || st.isSpeedLocked -> st.lockedDegreesSnapshot?.toActivityInfo()
                ?: ActivityInfo.SCREEN_ORIENTATION_LOCKED
            st.selectedMode == OrientationMode.AUTO_FULL_4WAY && st.forceSensorWhenHudActive ->
                ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
            else -> st.selectedMode.activityInfoValue
        }
        applier.applyRequestedOrientation(targetInfo)
    }

    fun onSurfaceRotationChanged(surfaceRotation: Int) {
        if (_state.value.currentSurfaceRotation != surfaceRotation) {
            _state.value = _state.value.copy(currentSurfaceRotation = surfaceRotation)
        }
    }

    suspend fun cycleNext(activity: Activity): OrientationMode =
        cycleNext(ActivityOrientationApplier(activity))

    suspend fun cycleNext(applier: OrientationApplier): OrientationMode {
        val next = _state.value.selectedMode.nextCycle()
        val msg = when (next) {
            OrientationMode.LOCK_REVERSE_PORTRAIT_180 -> "Đã khóa 180° (USB ▲)"
            OrientationMode.AUTO_FULL_4WAY -> "Đã bật xoay tự do AUTO 4W"
            OrientationMode.AUTO_FORCE_SENSOR -> "Đã bật ép cảm biến 4 hướng"
            else -> "Đã khóa ${next.degreesLabel}"
        }
        _state.value = _state.value.copy(
            selectedMode = next,
            isSpeedLocked = false,
            isQuickLocked = false,
            lockedDegreesSnapshot = null,
            currentSurfaceRotation = applier.currentSurfaceRotation(),
            lastFeedbackMessage = msg
        )
        persistMode(next)
        applyTo(applier)
        return next
    }

    fun quickLockCurrentAngle(activity: Activity) {
        quickLockCurrentAngle(ActivityOrientationApplier(activity))
    }

    fun quickLockCurrentAngle(applier: OrientationApplier) {
        val rot = applier.currentSurfaceRotation()
        val deg = surfaceRotationToDegrees(rot)
        _state.value = _state.value.copy(
            isQuickLocked = true,
            isSpeedLocked = false,
            currentSurfaceRotation = rot,
            lockedDegreesSnapshot = deg,
            lastFeedbackMessage = "Khóa nhanh góc ${deg}°"
        )
        applyTo(applier)
    }

    suspend fun setMode(mode: OrientationMode, activity: Activity) {
        setMode(mode, ActivityOrientationApplier(activity))
    }

    suspend fun setMode(mode: OrientationMode, applier: OrientationApplier) {
        _state.value = _state.value.copy(
            selectedMode = mode,
            isSpeedLocked = false,
            isQuickLocked = false,
            lockedDegreesSnapshot = null,
            currentSurfaceRotation = applier.currentSurfaceRotation(),
            lastFeedbackMessage = "Chế độ: ${mode.degreesLabel}"
        )
        persistMode(mode)
        applyTo(applier)
    }

    suspend fun setForceSensorWhenHudActive(enabled: Boolean, applier: OrientationApplier) {
        _state.value = _state.value.copy(
            forceSensorWhenHudActive = enabled,
            lastFeedbackMessage = if (enabled) "Đã bật ép cảm biến 4 hướng" else "Tắt ép cảm biến 4 hướng"
        )
        persistForceSensor(enabled)
        applyTo(applier)
    }

    suspend fun setAutoLockAboveSpeedKmh(speedKmh: Int, applier: OrientationApplier) {
        val normalized = speedKmh.coerceAtLeast(0)
        val shouldClearLock = normalized == 0 && _state.value.isSpeedLocked
        _state.value = _state.value.copy(
            autoLockAboveSpeedKmh = normalized,
            isSpeedLocked = if (shouldClearLock) false else _state.value.isSpeedLocked,
            lockedDegreesSnapshot = if (shouldClearLock) null else _state.value.lockedDegreesSnapshot,
            lastFeedbackMessage = if (normalized > 0) "Tự khóa khi ≥ $normalized km/h" else "Đã tắt tự khóa theo tốc độ"
        )
        persistAutoLockSpeedKmh(normalized)
        applyTo(applier)
    }

    fun onSpeedUpdate(speedKmh: Int, activity: Activity) {
        onSpeedUpdate(speedKmh, ActivityOrientationApplier(activity))
    }

    fun onSpeedUpdate(speedKmh: Int, applier: OrientationApplier) {
        val st = _state.value
        val threshold = st.autoLockAboveSpeedKmh
        if (threshold <= 0 || st.isQuickLocked || st.selectedMode !in setOf(
                OrientationMode.AUTO_FULL_4WAY,
                OrientationMode.AUTO_FORCE_SENSOR
            )
        ) return

        val shouldLock = speedKmh >= threshold
        val shouldUnlock = speedKmh <= (threshold - 7).coerceAtLeast(5)
        if (shouldLock && !st.isSpeedLocked) {
            val rot = applier.currentSurfaceRotation()
            val deg = surfaceRotationToDegrees(rot)
            _state.value = st.copy(
                isSpeedLocked = true,
                currentSurfaceRotation = rot,
                lockedDegreesSnapshot = deg,
                lastFeedbackMessage = "Tự khóa ${deg}° (≥ ${threshold} km/h)"
            )
            applyTo(applier)
        } else if (shouldUnlock && st.isSpeedLocked) {
            _state.value = st.copy(
                isSpeedLocked = false,
                lockedDegreesSnapshot = null,
                lastFeedbackMessage = "Mở lại xoay 4 hướng (< ${speedKmh + 1} km/h)"
            )
            applyTo(applier)
        }
    }

    private fun surfaceRotationToDegrees(rot: Int): Int = when (rot) {
        Surface.ROTATION_90 -> 90
        Surface.ROTATION_180 -> 180
        Surface.ROTATION_270 -> 270
        else -> 0
    }

    private fun Int.toActivityInfo(): Int = when (this) {
        90 -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        180 -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT
        270 -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
        else -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    }
}

typealias FourWayOrientationController = OrientationController
