package com.redmiwatch.navcopilot.fusion.throttle

import com.redmiwatch.navcopilot.core.model.DispatchPriority
import com.redmiwatch.navcopilot.core.model.HapticMilestone
import com.redmiwatch.navcopilot.core.model.ManeuverType
import com.redmiwatch.navcopilot.core.model.NavigationFrame

data class MilestoneThresholds(
    val m500: Int,
    val m200: Int,
    val m50: Int,
    val hysteresis500: Int = 60,
    val hysteresis200: Int = 40,
    val hysteresis50: Int = 25
) {
    companion object {
        val URBAN = MilestoneThresholds(m500 = 500, m200 = 200, m50 = 50)
        val HIGHWAY = MilestoneThresholds(m500 = 800, m200 = 350, m50 = 100, 80, 55, 35)
    }
}

data class ThrottleDecision(
    val shouldEmitWatchCard: Boolean,
    val shouldVibrate: Boolean,
    val priority: DispatchPriority,
    val milestone: HapticMilestone
)

/**
 * Hysteresis milestone throttler (500m -> 200m -> 50m / Turn Now) preventing haptic spam at traffic lights.
 */
class MilestoneThrottleStateMachine(
    private val minNormalBuzzGapMs: Long = 4_000L,
    private val newManeuverDebounceMs: Long = 600L
) {
    var currentMilestone: HapticMilestone = HapticMilestone.IDLE
        private set

    private var activeManeuverKey: String? = null
    private var pendingManeuverKey: String? = null
    private var pendingSinceMs: Long = 0L
    private var lastNormalBuzzMs: Long = Long.MIN_VALUE / 2

    fun evaluate(frame: NavigationFrame, speedKmh: Int, nowMs: Long): ThrottleDecision {
        if (frame.isArrived || frame.maneuver == ManeuverType.DESTINATION_ARRIVED) {
            if (currentMilestone == HapticMilestone.ARRIVED) {
                return ThrottleDecision(false, false, DispatchPriority.SILENT_HUD_ONLY, HapticMilestone.ARRIVED)
            }
            currentMilestone = HapticMilestone.ARRIVED
            lastNormalBuzzMs = nowMs
            return ThrottleDecision(true, true, DispatchPriority.MILESTONE_NORMAL, HapticMilestone.ARRIVED)
        }

        val thresholds = if (speedKmh >= 70) MilestoneThresholds.HIGHWAY else MilestoneThresholds.URBAN
        val dist = frame.distanceMeters

        // 1. Detect maneuver switch (600ms debounce unless <= 150m urgent turn or very first frame)
        if (frame.maneuverKey != activeManeuverKey) {
            val isFirstFrame = activeManeuverKey == null
            val isUrgentNewTurn = dist != null && dist <= 150
            if (!isFirstFrame && !isUrgentNewTurn) {
                if (pendingManeuverKey != frame.maneuverKey) {
                    pendingManeuverKey = frame.maneuverKey
                    pendingSinceMs = nowMs
                    return ThrottleDecision(false, false, DispatchPriority.SILENT_HUD_ONLY, currentMilestone)
                }
                if (nowMs - pendingSinceMs < newManeuverDebounceMs) {
                    return ThrottleDecision(false, false, DispatchPriority.SILENT_HUD_ONLY, currentMilestone)
                }
            }
            activeManeuverKey = frame.maneuverKey
            pendingManeuverKey = null
            currentMilestone = jumpToInitialMilestone(dist, thresholds)
            val isImminent = currentMilestone == HapticMilestone.M50_NOW
            val canBuzz = isImminent || (nowMs - lastNormalBuzzMs >= minNormalBuzzGapMs)
            if (canBuzz) lastNormalBuzzMs = nowMs
            return ThrottleDecision(
                shouldEmitWatchCard = true,
                shouldVibrate = canBuzz,
                priority = if (isImminent) DispatchPriority.PREEMPT_IMMEDIATE else DispatchPriority.MILESTONE_NORMAL,
                milestone = currentMilestone
            )
        }

        pendingManeuverKey = null
        if (dist == null) {
            return ThrottleDecision(false, false, DispatchPriority.SILENT_HUD_ONLY, currentMilestone)
        }

        // 2. Hysteresis rollback on GPS drift (never re-fires buzz on minor oscillation)
        when (currentMilestone) {
            HapticMilestone.M50_NOW -> if (dist > thresholds.m50 + thresholds.hysteresis50) {
                currentMilestone = HapticMilestone.M200
            }
            HapticMilestone.M200 -> if (dist > thresholds.m200 + thresholds.hysteresis200) {
                currentMilestone = HapticMilestone.M500
            }
            HapticMilestone.M500 -> if (dist > thresholds.m500 + thresholds.hysteresis500) {
                currentMilestone = HapticMilestone.NEW_MANEUVER
            }
            else -> Unit
        }

        // 3. Advance milestone forward
        val next = when (currentMilestone) {
            HapticMilestone.IDLE, HapticMilestone.NEW_MANEUVER -> when {
                dist <= thresholds.m50 -> HapticMilestone.M50_NOW
                dist <= thresholds.m200 -> HapticMilestone.M200
                dist <= thresholds.m500 -> HapticMilestone.M500
                else -> null
            }
            HapticMilestone.M500 -> when {
                dist <= thresholds.m50 -> HapticMilestone.M50_NOW
                dist <= thresholds.m200 -> HapticMilestone.M200
                else -> null
            }
            HapticMilestone.M200 -> if (dist <= thresholds.m50) HapticMilestone.M50_NOW else null
            else -> null
        } ?: return ThrottleDecision(false, false, DispatchPriority.SILENT_HUD_ONLY, currentMilestone)

        currentMilestone = next
        val isImminent = next == HapticMilestone.M50_NOW
        val canBuzz = isImminent || (nowMs - lastNormalBuzzMs >= minNormalBuzzGapMs)
        if (canBuzz) lastNormalBuzzMs = nowMs

        return ThrottleDecision(
            shouldEmitWatchCard = true,
            shouldVibrate = canBuzz,
            priority = if (isImminent) DispatchPriority.PREEMPT_IMMEDIATE else DispatchPriority.MILESTONE_NORMAL,
            milestone = next
        )
    }

    private fun jumpToInitialMilestone(dist: Int?, t: MilestoneThresholds): HapticMilestone = when {
        dist == null -> HapticMilestone.NEW_MANEUVER
        dist <= t.m50 -> HapticMilestone.M50_NOW
        dist <= t.m200 -> HapticMilestone.M200
        dist <= t.m500 -> HapticMilestone.M500
        else -> HapticMilestone.NEW_MANEUVER
    }

    fun reset() {
        currentMilestone = HapticMilestone.IDLE
        activeManeuverKey = null
        pendingManeuverKey = null
        pendingSinceMs = 0L
        lastNormalBuzzMs = Long.MIN_VALUE / 2
    }
}
