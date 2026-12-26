package com.redmiwatch.navcopilot.bridge.waze

import android.content.Context
import android.content.pm.PackageManager
import com.redmiwatch.navcopilot.core.model.NotificationSnapshot
import com.redmiwatch.navcopilot.core.model.RawRgbaBitmap

enum class WazeTrustMode {
    FULL_WAZE,
    HAZARD_ONLY,
    IGNORED
}

data class WazeVariantInfo(
    val packageName: String,
    val appLabel: String,
    val versionName: String?,
    val confidenceScore: Int,
    val detectionSignals: List<String>,
    val isOfficialWaze: Boolean,
    val trustMode: WazeTrustMode,
    val isAutoDetected: Boolean,
    val lastNotificationMs: Long = 0L
)

data class WazeWhitelistConfig(
    val autoDetectEnabled: Boolean = true,
    val preferredPrimaryPackage: String? = null,
    val entries: Map<String, WazeTrustMode> = mapOf(
        "com.waze" to WazeTrustMode.FULL_WAZE,
        "com.chisadin.wazemod" to WazeTrustMode.FULL_WAZE,
        "com.chisadin.linhtinh" to WazeTrustMode.FULL_WAZE
    )
)

/**
 * Pure-JVM Waze / Waze Mod Dynamic Package & Notification Sniffer (0..100 score).
 * Detects cloned/renamed mods without hardcoding only com.waze.
 */
class WazePackageSniffer(
    private val context: Context? = null
) {
    fun scanInstalledVariants(config: WazeWhitelistConfig): List<WazeVariantInfo> {
        val ctx = context ?: return emptyList()
        val pm = ctx.packageManager
        val packages = runCatching {
            pm.getInstalledPackages(PackageManager.GET_META_DATA)
        }.getOrDefault(emptyList())

        return packages.mapNotNull { pkgInfo ->
            val pkg = pkgInfo.packageName
            val appInfo = pkgInfo.applicationInfo ?: return@mapNotNull null
            val label = pm.getApplicationLabel(appInfo).toString()
            val signals = mutableListOf<String>()
            var score = 0

            when {
                pkg == "com.waze" -> {
                    score += 50
                    signals.add("Gói chính thức com.waze")
                }
                pkg in WazeModSourceDetector.WAZE_MOD_PACKAGES -> {
                    score += 50
                    signals.add("Gói Waze Mod hỗ trợ Data API")
                }
                WAZE_PKG_REGEX.containsMatchIn(pkg) -> {
                    score += 35
                    signals.add("Tên gói khớp Waze/Mod")
                }
            }
            if (label.contains("waze", ignoreCase = true)) {
                score += 20
                signals.add("Tên app chứa 'Waze'")
            }
            val metaKeys = appInfo.metaData?.keySet()?.joinToString(" ").orEmpty()
            if (metaKeys.contains("waze", ignoreCase = true) || metaKeys.contains("freemap", ignoreCase = true)) {
                score += 25
                signals.add("Metadata chứa chữ ký Waze")
            }

            val savedMode = config.entries[pkg]
            if (score < 40 && savedMode == null) return@mapNotNull null

            WazeVariantInfo(
                packageName = pkg,
                appLabel = label,
                versionName = pkgInfo.versionName,
                confidenceScore = score.coerceAtMost(100),
                detectionSignals = signals,
                isOfficialWaze = pkg == "com.waze",
                trustMode = savedMode ?: if (score >= 60) WazeTrustMode.FULL_WAZE else WazeTrustMode.HAZARD_ONLY,
                isAutoDetected = score >= 60
            )
        }.sortedByDescending { it.confidenceScore }
    }

    fun isPackageNameSuspect(pkg: String, channelId: String?): Boolean =
        WAZE_PKG_REGEX.containsMatchIn(pkg) ||
            (channelId != null && WAZE_CHANNEL_REGEX.containsMatchIn(channelId))

    fun scoreNotificationSnapshot(snapshot: NotificationSnapshot): Int {
        var score = 0
        val combined = buildString {
            append(snapshot.title.orEmpty()).append(' ')
            append(snapshot.text.orEmpty()).append(' ')
            append(snapshot.bigText.orEmpty()).append(' ')
            append(snapshot.remoteViewTexts.joinToString(" "))
        }
        if (snapshot.packageName == "com.waze" || snapshot.packageName in WazeModSourceDetector.WAZE_MOD_PACKAGES) {
            score += 50
        } else if (WAZE_PKG_REGEX.containsMatchIn(snapshot.packageName)) {
            score += 35
        }
        if (snapshot.channelId != null && WAZE_CHANNEL_REGEX.containsMatchIn(snapshot.channelId!!)) {
            score += 25
        }
        if (WAZE_CONTENT_REGEX.containsMatchIn(combined)) {
            score += 30
        }
        if (snapshot.largeIconPixels != null && hasWazeCyanSignature(snapshot.largeIconPixels!!)) {
            score += 15
        }
        return score.coerceAtMost(100)
    }

    /** Pure-JVM HSV check for Waze signature cyan icon pixels (H in 185..205, S > 0.55, V > 0.55). */
    fun hasWazeCyanSignature(raw: RawRgbaBitmap): Boolean {
        if (raw.width <= 0 || raw.height <= 0 || raw.pixels.isEmpty()) return false
        val total = raw.width * raw.height
        val step = (total / 256).coerceAtLeast(1)
        var sampled = 0
        var hits = 0
        var i = 0
        while (i < raw.pixels.size && i < total) {
            val argb = raw.pixels[i]
            val a = (argb ushr 24) and 0xFF
            if (a > 64) {
                val r = ((argb ushr 16) and 0xFF) / 255f
                val g = ((argb ushr 8) and 0xFF) / 255f
                val b = (argb and 0xFF) / 255f
                val maxC = maxOf(r, g, b)
                val minC = minOf(r, g, b)
                val delta = maxC - minC
                val s = if (maxC == 0f) 0f else delta / maxC
                val h = if (delta == 0f) 0f else when (maxC) {
                    r -> 60f * (((g - b) / delta) % 6f)
                    g -> 60f * (((b - r) / delta) + 2f)
                    else -> 60f * (((r - g) / delta) + 4f)
                }.let { if (it < 0f) it + 360f else it }
                if (h in 185f..205f && s > 0.55f && maxC > 0.55f) hits++
            }
            sampled++
            i += step
        }
        return sampled > 0 && hits.toFloat() / sampled.toFloat() >= 0.18f
    }

    companion object {
        private val WAZE_PKG_REGEX = Regex("(?i)(waze|rvx\\.waze|waze[_.-]?mod|waze[_.-]?clone|chisadin\\.wazemod|chisadin\\.linhtinh)")
        private val WAZE_CHANNEL_REGEX = Regex("(?i)(waze|speed|camera|hazard|alerts?|traffic|driving|nav)")
        private val WAZE_CONTENT_REGEX = Regex(
            "(?i)(police reported|cảnh sát phía trước|bắn tốc độ|phạt nguội|speed camera|red light camera|reported ahead|đã báo cáo|waze)"
        )
    }
}
