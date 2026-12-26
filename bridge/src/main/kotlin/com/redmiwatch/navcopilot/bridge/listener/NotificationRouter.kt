package com.redmiwatch.navcopilot.bridge.listener

import com.redmiwatch.navcopilot.bridge.gemini.GeminiResponsePipeline
import com.redmiwatch.navcopilot.bridge.gmaps.GoogleMapsParser
import com.redmiwatch.navcopilot.bridge.waze.WazePackageSniffer
import com.redmiwatch.navcopilot.bridge.waze.WazeParseOutput
import com.redmiwatch.navcopilot.bridge.waze.WazeParser
import com.redmiwatch.navcopilot.bridge.waze.WazeTrustMode
import com.redmiwatch.navcopilot.bridge.waze.WazeWhitelistConfig
import com.redmiwatch.navcopilot.core.contract.NotificationBridgeRoute
import com.redmiwatch.navcopilot.core.contract.NotificationBridgeSink
import com.redmiwatch.navcopilot.core.model.GeminiOrigin
import com.redmiwatch.navcopilot.core.model.GeminiWatchCard
import com.redmiwatch.navcopilot.core.model.HazardAlert
import com.redmiwatch.navcopilot.core.model.NavSource
import com.redmiwatch.navcopilot.core.model.NavigationFrame
import com.redmiwatch.navcopilot.core.model.NotificationSnapshot

/**
 * Implements NotificationBridgeSink to route parsed snapshots into DualNavFusionEngine callbacks.
 */
class NotificationRouter(
    private val wazeWhitelistProvider: () -> WazeWhitelistConfig,
    private val wazeSniffer: WazePackageSniffer = WazePackageSniffer(),
    private val gmapsParser: GoogleMapsParser = GoogleMapsParser(),
    private val wazeParser: WazeParser = WazeParser(gmapsParser),
    private val geminiPipeline: GeminiResponsePipeline = GeminiResponsePipeline(),
    private val onNavigationFrame: (NavigationFrame) -> Unit,
    private val onHazardAlert: (HazardAlert) -> Unit,
    private val onSpeedLimitOnly: (Int, NavSource) -> Unit = { _, _ -> },
    private val onGeminiCard: (GeminiWatchCard) -> Unit,
    private val onNavSessionEnded: (NavSource) -> Unit,
    private val onCandidateDetected: (String, Int) -> Unit = { _, _ -> },
    private val onHeartbeatSeen: (NotificationBridgeRoute, String, Long) -> Unit = { _, _, _ -> }
) : NotificationBridgeSink {

    override fun classifyPackage(packageName: String, channelId: String?): NotificationBridgeRoute {
        val wl = wazeWhitelistProvider()
        val trustMode = wl.entries[packageName]
        return when {
            packageName == "com.google.android.apps.maps" -> NotificationBridgeRoute.GOOGLE_MAPS
            packageName == "com.google.android.apps.bard" -> NotificationBridgeRoute.GEMINI_BARD
            packageName == "com.google.android.googlequicksearchbox" -> NotificationBridgeRoute.GEMINI_GOOGLE_APP
            trustMode != null && trustMode != WazeTrustMode.IGNORED -> NotificationBridgeRoute.WAZE_PRIMARY
            wl.autoDetectEnabled && wazeSniffer.isPackageNameSuspect(packageName, channelId) ->
                NotificationBridgeRoute.WAZE_CANDIDATE
            else -> NotificationBridgeRoute.IGNORE
        }
    }

    override fun onSnapshotPosted(route: NotificationBridgeRoute, snapshot: NotificationSnapshot) {
        when (route) {
            NotificationBridgeRoute.GOOGLE_MAPS -> {
                gmapsParser.parse(snapshot)?.let(onNavigationFrame)
            }
            NotificationBridgeRoute.WAZE_PRIMARY -> {
                val allowNav = wazeWhitelistProvider().entries[snapshot.packageName] == WazeTrustMode.FULL_WAZE
                dispatchWaze(snapshot, allowNav = allowNav)
            }
            NotificationBridgeRoute.WAZE_CANDIDATE -> {
                val score = wazeSniffer.scoreNotificationSnapshot(snapshot)
                if (score >= 60) {
                    onCandidateDetected(snapshot.packageName, score)
                    dispatchWaze(snapshot, allowNav = false)
                }
            }
            NotificationBridgeRoute.GEMINI_BARD -> {
                extractGeminiText(snapshot)?.let { raw ->
                    geminiPipeline.process(raw, GeminiOrigin.NOTIFICATION_BARD).firstOrNull()?.let(onGeminiCard)
                }
            }
            NotificationBridgeRoute.GEMINI_GOOGLE_APP -> {
                extractGeminiText(snapshot)?.let { raw ->
                    geminiPipeline.process(raw, GeminiOrigin.NOTIFICATION_GOOGLE_APP).firstOrNull()?.let(onGeminiCard)
                }
            }
            NotificationBridgeRoute.IGNORE -> Unit
        }
    }

    override fun onHeartbeat(route: NotificationBridgeRoute, packageName: String, postTimeMs: Long) {
        onHeartbeatSeen(route, packageName, postTimeMs)
    }

    override fun onNavNotificationRemoved(route: NotificationBridgeRoute, packageName: String) {
        val source = when (route) {
            NotificationBridgeRoute.GOOGLE_MAPS -> NavSource.GOOGLE_MAPS
            NotificationBridgeRoute.WAZE_PRIMARY -> if (packageName == "com.waze") NavSource.WAZE else NavSource.WAZE_MOD
            else -> return
        }
        onNavSessionEnded(source)
    }

    private fun dispatchWaze(snapshot: NotificationSnapshot, allowNav: Boolean) {
        when (val out = wazeParser.parse(snapshot)) {
            is WazeParseOutput.Hazard -> onHazardAlert(out.alert)
            is WazeParseOutput.Navigation -> if (allowNav) onNavigationFrame(out.frame)
            is WazeParseOutput.SpeedLimitOnly -> {
                val src = if (snapshot.packageName == "com.waze") NavSource.WAZE else NavSource.WAZE_MOD
                onSpeedLimitOnly(out.limitKmh, src)
            }
            null -> Unit
        }
    }

    private fun extractGeminiText(s: NotificationSnapshot): String? {
        val candidate = s.bigText?.takeIf { it.length >= 20 }
            ?: s.text?.takeIf { it.length >= 20 }
            ?: return null
        if (GEMINI_NOISE_RE.containsMatchIn(candidate)) return null
        return candidate
    }

    companion object {
        private val GEMINI_NOISE_RE = Regex("(?i)(cập nhật ứng dụng|mẹo sử dụng|tip:|try asking|update available)")
    }
}
