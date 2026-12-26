package com.redmiwatch.navcopilot.bridge.gmaps

import com.redmiwatch.navcopilot.core.model.ManeuverType
import com.redmiwatch.navcopilot.core.model.NavSource
import com.redmiwatch.navcopilot.core.model.NavigationFrame
import com.redmiwatch.navcopilot.core.model.NotificationSnapshot
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Pure-JVM Google Maps VN/EN notification parser with Text + Bitmap classification fusion.
 */
class GoogleMapsParser(
    private val bitmapClassifier: ManeuverBitmapClassifier = ManeuverBitmapClassifier()
) {
    private var lastKnownManeuver: ManeuverType = ManeuverType.UNKNOWN
    private var lastKnownStreet: String = ""
    private var lastKnownMs: Long = 0L

    fun parse(snapshot: NotificationSnapshot): NavigationFrame? {
        val titleLine = listOfNotNull(snapshot.titleBig, snapshot.title)
            .map { it.trim() }
            .firstOrNull { it.isNotEmpty() }
            .orEmpty()
        val bodyLine = listOfNotNull(snapshot.bigText, snapshot.text)
            .plus(snapshot.remoteViewTexts)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString(" • ")
        val metaLine = listOfNotNull(snapshot.subText, snapshot.infoText)
            .plus(snapshot.remoteViewTexts)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString(" • ")

        val combinedForManeuver = "$titleLine • $bodyLine"
        if (combinedForManeuver.trim('•', ' ').isEmpty()) return null

        val distanceMeters = parseDistanceMeters(titleLine) ?: parseDistanceMeters(bodyLine)
        val distanceDisplay = distanceMeters?.let(::formatDistanceDisplay)

        val textManeuver = classifyManeuverFromText(combinedForManeuver)
        val arrowPixels = snapshot.largeIconPixels ?: snapshot.remoteViewArrowPixels
        val bitmapResult = arrowPixels?.let { bitmapClassifier.classifyRgbaPixels(it) }

        val streetName = cleanStreetName(
            snapshot.text?.takeIf { it.isNotBlank() }
                ?: snapshot.bigText?.takeIf { it.isNotBlank() }
                ?: titleLine
        )

        val (resolvedManeuver, confidence) = fuseTextAndBitmap(
            textManeuver = textManeuver,
            bitmapResult = bitmapResult,
            streetName = streetName,
            nowMs = snapshot.postTimeMs
        )

        if (resolvedManeuver != ManeuverType.UNKNOWN) {
            lastKnownManeuver = resolvedManeuver
            lastKnownStreet = streetName
            lastKnownMs = snapshot.postTimeMs
        }

        val remainingMinutes = parseRemainingMinutes(metaLine)
        val etaClockText = parseEtaClock(metaLine)
        val remainingDistanceMeters = parseRemainingDistanceMeters(metaLine)

        return NavigationFrame(
            source = NavSource.GOOGLE_MAPS,
            sourcePackage = snapshot.packageName,
            maneuver = resolvedManeuver,
            maneuverConfidence = confidence,
            distanceMeters = distanceMeters,
            distanceDisplay = distanceDisplay,
            streetName = streetName,
            instructionText = bodyLine.ifBlank { titleLine }.take(140),
            etaClockText = etaClockText,
            remainingMinutes = remainingMinutes,
            remainingDistanceMeters = remainingDistanceMeters,
            isRerouting = resolvedManeuver == ManeuverType.REROUTING,
            isArrived = resolvedManeuver == ManeuverType.DESTINATION_ARRIVED,
            timestampMs = snapshot.postTimeMs
        )
    }

    private fun fuseTextAndBitmap(
        textManeuver: ManeuverType?,
        bitmapResult: BitmapClassification?,
        streetName: String,
        nowMs: Long
    ): Pair<ManeuverType, Float> {
        val bmType = bitmapResult?.type ?: ManeuverType.UNKNOWN
        val bmConf = bitmapResult?.confidence ?: 0f

        if (textManeuver != null && textManeuver.name.startsWith("ROUNDABOUT_EXIT_")) {
            return textManeuver to 0.98f
        }
        if (textManeuver in setOf(
                ManeuverType.TURN_LEFT, ManeuverType.TURN_RIGHT,
                ManeuverType.SHARP_LEFT, ManeuverType.SHARP_RIGHT,
                ManeuverType.U_TURN_LEFT, ManeuverType.U_TURN_RIGHT,
                ManeuverType.DESTINATION_ARRIVED, ManeuverType.REROUTING
            )
        ) {
            return textManeuver!! to 0.95f
        }
        if (textManeuver == null && bmType != ManeuverType.UNKNOWN && bmConf >= 0.72f) {
            return bmType to bmConf
        }
        if (textManeuver == ManeuverType.STRAIGHT &&
            bmType in setOf(
                ManeuverType.TURN_LEFT, ManeuverType.TURN_RIGHT,
                ManeuverType.FORK_LEFT, ManeuverType.FORK_RIGHT
            ) && bmConf >= 0.78f
        ) {
            return bmType to bmConf
        }
        if (textManeuver != null) {
            return textManeuver to 0.85f
        }
        if (bmType != ManeuverType.UNKNOWN && bmConf >= 0.58f) {
            return bmType to bmConf
        }
        if (lastKnownManeuver != ManeuverType.UNKNOWN &&
            streetName.equals(lastKnownStreet, ignoreCase = true) &&
            (nowMs - lastKnownMs) <= 8_000L
        ) {
            return lastKnownManeuver to 0.35f
        }
        return ManeuverType.UNKNOWN to 0.35f
    }

    fun parseDistanceMeters(text: String): Int? {
        // Normalize thousands dot like "1.200 m" -> "1200 m"
        val normalized = THOUSANDS_DOT_RE.replace(text) { it.groupValues[1] + it.groupValues[2] }
        DIST_KM_RE.find(normalized)?.groupValues?.getOrNull(1)?.replace(',', '.')?.toDoubleOrNull()?.let {
            return (it * 1000.0).roundToInt()
        }
        DIST_M_RE.find(normalized)?.groupValues?.getOrNull(1)?.replace(',', '.')?.toDoubleOrNull()?.let {
            return it.roundToInt()
        }
        DIST_MI_RE.find(normalized)?.groupValues?.getOrNull(1)?.replace(',', '.')?.toDoubleOrNull()?.let {
            return (it * 1609.34).roundToInt()
        }
        DIST_FT_RE.find(normalized)?.groupValues?.getOrNull(1)?.toDoubleOrNull()?.let {
            return (it * 0.3048).roundToInt()
        }
        DIST_YD_RE.find(normalized)?.groupValues?.getOrNull(1)?.toDoubleOrNull()?.let {
            return (it * 0.9144).roundToInt()
        }
        return null
    }

    fun parseRemainingMinutes(text: String): Int? {
        REM_HR_MIN_VN_RE.find(text)?.let {
            return it.groupValues[1].toInt() * 60 + it.groupValues[2].toInt()
        }
        REM_HR_MIN_EN_RE.find(text)?.let {
            return it.groupValues[1].toInt() * 60 + it.groupValues[2].toInt()
        }
        REM_MIN_VN_RE.find(text)?.let { return it.groupValues[1].toInt() }
        REM_MIN_EN_RE.find(text)?.let { return it.groupValues[1].toInt() }
        return null
    }

    fun parseEtaClock(text: String): String? {
        ETA_12H_RE.find(text)?.let { m ->
            val h = m.groupValues[1].toInt()
            val min = m.groupValues[2]
            val ampm = m.groupValues[3].uppercase(Locale.US)
            val h24 = when {
                ampm == "PM" && h < 12 -> h + 12
                ampm == "AM" && h == 12 -> 0
                else -> h
            }
            return String.format(Locale.US, "%02d:%s", h24, min)
        }
        ETA_24H_RE.find(text)?.let { m ->
            return String.format(Locale.US, "%02d:%s", m.groupValues[1].toInt(), m.groupValues[2])
        }
        return null
    }

    fun parseRemainingDistanceMeters(metaLine: String): Int? {
        if (metaLine.isBlank()) return null
        val segments = metaLine.split('•', '·', '|')
        for (seg in segments) {
            if (seg.contains("km", ignoreCase = true) || Regex("(?i)\\b\\d+\\s*m\\b").containsMatchIn(seg)) {
                parseDistanceMeters(seg)?.let { return it }
            }
        }
        return null
    }

    fun classifyManeuverFromText(text: String): ManeuverType? =
        MANEUVER_RULES.firstOrNull { it.second.containsMatchIn(text) }?.first

    fun cleanStreetName(raw: String): String {
        val beforeSep = raw.substringBefore('•').substringBefore('·').substringBefore('|').trim()
        val stripped = beforeSep
            .replace(VN_STREET_PREFIX_RE, "")
            .replace(EN_STREET_PREFIX_RE, "")
            .trim()
        val candidate = stripped.ifBlank { beforeSep }
        // If only a distance token remains, return empty
        return if (Regex("^(?i)\\d+(?:[.,]\\d+)?\\s*(?:m|km|mi|ft|yd)$").matches(candidate)) "" else candidate
    }

    private fun formatDistanceDisplay(meters: Int): String =
        if (meters >= 1000) String.format(Locale("vi", "VN"), "%.1f km", meters / 1000f)
        else "$meters m"

    companion object {
        private val THOUSANDS_DOT_RE = Regex("(\\d)\\.(\\d{3})\\b")
        private val DIST_M_RE = Regex("(?i)(\\d{1,4}(?:[.,]\\d)?)\\s*(?:m|mét|met|meters?)\\b(?!\\s*/\\s*[sh])")
        private val DIST_KM_RE = Regex("(?i)(\\d{1,3}(?:[.,]\\d{1,2})?)\\s*(?:km|cây số|kilometers?)\\b(?!\\s*/\\s*h)")
        private val DIST_MI_RE = Regex("(?i)(\\d{1,3}(?:[.,]\\d{1,2})?)\\s*(?:mi|miles?)\\b")
        private val DIST_FT_RE = Regex("(?i)(\\d{2,4})\\s*(?:ft|feet)\\b")
        private val DIST_YD_RE = Regex("(?i)(\\d{2,4})\\s*(?:yd|yards?)\\b")

        private val REM_HR_MIN_VN_RE = Regex("(?i)(\\d{1,2})\\s*(?:giờ|g|tiếng)\\s*(\\d{1,2})\\s*(?:phút|ph|p)")
        private val REM_HR_MIN_EN_RE = Regex("(?i)(\\d{1,2})\\s*(?:hr|h|hours?)\\s*(\\d{1,2})\\s*(?:min|m)")
        private val REM_MIN_VN_RE = Regex("(?i)(\\d{1,3})\\s*(?:phút|ph|p)\\b")
        private val REM_MIN_EN_RE = Regex("(?i)(\\d{1,3})\\s*(?:min|mins|minutes?)\\b")

        private val ETA_12H_RE = Regex("(?i)(0?\\d|1[0-2]):([0-5]\\d)\\s*(AM|PM)")
        private val ETA_24H_RE = Regex("(?i)(?:dự kiến|đến(?:\\s*lúc)?|eta|arrive)?\\s*([01]?\\d|2[0-3]):([0-5]\\d)\\b")

        private val VN_STREET_PREFIX_RE = Regex(
            "^(?i)(?:tại\\s*vòng\\s*xuyến.*?lối\\s*ra\\s*(?:thứ\\s*)?\\d+|rẽ\\s*(?:ngoặt\\s*)?(?:trái|phải)|quẹo\\s*(?:gắt\\s*)?(?:trái|phải)|chếch\\s*(?:sang\\s*)?(?:trái|phải)|quay đầu(?:\\s*sang\\s*(?:trái|phải))?|tiếp tục(?:\\s*đi\\s*thẳng)?|đi\\s*(?:thẳng|về\\s*hướng)|giữ\\s*(?:làn\\s*)?(?:bên\\s*)?(?:trái|phải)|nhập\\s*làn)\\s*(?:vào|lên|theo|sang|đến|qua|ở)?\\s*"
        )
        private val EN_STREET_PREFIX_RE = Regex(
            "^(?i)(?:at the roundabout,\\s*take the \\w+ exit|turn\\s*(?:slight|sharp)?\\s*(?:left|right)|keep\\s*(?:left|right)|make a u-?turn|continue(?:\\s*straight)?|head\\s*\\w+|merge(?:\\s*(?:left|right))?|take\\s*(?:the\\s*)?\\w*\\s*exit)\\s*(?:onto|toward|on|via|at|to)?\\s*"
        )

        private val MANEUVER_RULES: List<Pair<ManeuverType, Regex>> = listOf(
            ManeuverType.DESTINATION_ARRIVED to Regex("(?i)(bạn đã đến|đã đến nơi|đã đến đích|điểm đến ở bên|you have arrived|arrived at|destination is on)"),
            ManeuverType.REROUTING to Regex("(?i)(đang tìm lại|đang tính lại lộ trình|đang định tuyến lại|rerouting|recalculating)"),
            ManeuverType.ROUNDABOUT_EXIT_1 to Regex("(?i)(?:vòng xuyến|bùng binh).*?(?:lối ra|ra)\\s*(?:thứ\\s*)?(?:1|nhất)|roundabout.*?(?:1st|first)\\s*exit"),
            ManeuverType.ROUNDABOUT_EXIT_2 to Regex("(?i)(?:vòng xuyến|bùng binh).*?(?:lối ra|ra)\\s*(?:thứ\\s*)?(?:2|hai)|roundabout.*?(?:2nd|second)\\s*exit"),
            ManeuverType.ROUNDABOUT_EXIT_3 to Regex("(?i)(?:vòng xuyến|bùng binh).*?(?:lối ra|ra)\\s*(?:thứ\\s*)?(?:3|ba)|roundabout.*?(?:3rd|third)\\s*exit"),
            ManeuverType.ROUNDABOUT_EXIT_4 to Regex("(?i)(?:vòng xuyến|bùng binh).*?(?:lối ra|ra)\\s*(?:thứ\\s*)?(?:4|tư|bốn)|roundabout.*?(?:4th|fourth)\\s*exit"),
            ManeuverType.ROUNDABOUT_EXIT_5 to Regex("(?i)(?:vòng xuyến|bùng binh).*?(?:lối ra|ra)\\s*(?:thứ\\s*)?(?:5|năm)|roundabout.*?(?:5th|fifth)\\s*exit"),
            ManeuverType.ROUNDABOUT_GENERIC to Regex("(?i)(vòng xuyến|bùng binh|đi vào vòng xoay|roundabout|rotary)"),
            ManeuverType.U_TURN_RIGHT to Regex("(?i)(quay đầu\\s*(?:sang\\s*)?phải|u-?turn\\s*right)"),
            ManeuverType.U_TURN_LEFT to Regex("(?i)(quay đầu(?:\\s*(?:sang\\s*)?trái)?|làm một cú quay đầu|make a u-?turn(?:\\s*left)?|u-?turn)"),
            ManeuverType.SHARP_LEFT to Regex("(?i)(ngoặt gấp\\s*(?:sang\\s*)?trái|rẽ ngoặt\\s*trái|quẹo gắt\\s*trái|sharp left)"),
            ManeuverType.SHARP_RIGHT to Regex("(?i)(ngoặt gấp\\s*(?:sang\\s*)?phải|rẽ ngoặt\\s*phải|quẹo gắt\\s*phải|sharp right)"),
            ManeuverType.SLIGHT_LEFT to Regex("(?i)(chếch\\s*(?:sang\\s*)?trái|đi lệch\\s*(?:sang\\s*)?trái|giữ\\s*(?:làn\\s*)?(?:bên\\s*)?trái|slight left|keep left|bear left)"),
            ManeuverType.SLIGHT_RIGHT to Regex("(?i)(chếch\\s*(?:sang\\s*)?phải|đi lệch\\s*(?:sang\\s*)?phải|giữ\\s*(?:làn\\s*)?(?:bên\\s*)?phải|slight right|keep right|bear right)"),
            ManeuverType.FORK_LEFT to Regex("(?i)(ngã ba.*?trái|rẽ nhánh\\s*trái|fork.*?left|take the left fork)"),
            ManeuverType.FORK_RIGHT to Regex("(?i)(ngã ba.*?phải|rẽ nhánh\\s*phải|fork.*?right|take the right fork)"),
            ManeuverType.MERGE_LEFT to Regex("(?i)(nhập làn\\s*(?:vào\\s*)?(?:bên\\s*)?trái|hòa dòng.*?trái|merge\\s*left)"),
            ManeuverType.MERGE_RIGHT to Regex("(?i)(nhập làn\\s*(?:vào\\s*)?(?:bên\\s*)?phải|hòa dòng.*?phải|nhập làn|merge\\s*right|merge onto)"),
            ManeuverType.RAMP_LEFT to Regex("(?i)(lối ra\\s*(?:bên\\s*)?trái|nhánh rẽ\\s*trái|take.*?exit.*?left|ramp.*?left)"),
            ManeuverType.RAMP_RIGHT to Regex("(?i)(lối ra\\s*(?:bên\\s*)?phải|ra khỏi cao tốc|lối lên|take.*?(?:the\\s*)?exit|ramp.*?right)"),
            ManeuverType.TURN_LEFT to Regex("(?i)((?:rẽ|quẹo)\\s*(?:sang\\s*)?trái|turn left)"),
            ManeuverType.TURN_RIGHT to Regex("(?i)((?:rẽ|quẹo)\\s*(?:sang\\s*)?phải|turn right)"),
            ManeuverType.STRAIGHT to Regex("(?i)(đi thẳng|tiếp tục\\s*(?:đi\\s*)?thẳng|tiếp tục theo|đi về hướng|continue straight|head\\s*(?:north|south|east|west)|go straight|continue on)")
        )
    }
}
