package com.redmiwatch.navcopilot.bridge.gemini

import com.redmiwatch.navcopilot.core.model.CockpitViewTab
import com.redmiwatch.navcopilot.core.model.ExtractedDestination
import com.redmiwatch.navcopilot.core.model.GeminiOrigin
import com.redmiwatch.navcopilot.core.model.GeminiWatchCard
import com.redmiwatch.navcopilot.core.model.MediaAction
import com.redmiwatch.navcopilot.core.model.OrchestratorCommand
import com.redmiwatch.navcopilot.core.model.TravelMode
import com.redmiwatch.navcopilot.core.model.WatchCardLayoutProfile
import java.util.UUID

class MarkdownWatchSanitizer {
    fun sanitize(raw: String, glyphFilter: (String) -> String = { it }): String {
        var s = raw
            .replace(CODE_BLOCK_RE, " [Mã code] ")
            .replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace(HTML_TAG_RE, "")
            .replace(MD_LINK_RE, "$1")
            .replace(RAW_URL_RE, "")
            .replace(MD_TABLE_SEP_RE, "")
            .replace(MD_HEADER_RE, "▸ $1")
            .replace(MD_BOLD_RE, "$2")
            .replace(MD_ITALIC_RE, "$1")
            .replace(MD_BULLET_RE, "• ")
            .replace(Regex("[“”„]"), "\"")
            .replace(Regex("[‘’]"), "'")
            .replace(Regex("[–—]"), "-")
            .replace('\u00A0', ' ')

        s = s.lines().joinToString("\n") { line ->
            val trimmed = line.trim()
            if (trimmed.startsWith("|") && trimmed.endsWith("|")) {
                trimmed.trim('|').split('|').joinToString(" · ") { it.trim() }
            } else trimmed
        }
        s = s.replace(Regex("[ \\t]{2,}"), " ")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
        return glyphFilter(s)
    }

    companion object {
        private val CODE_BLOCK_RE = Regex("```[\\s\\S]*?```")
        private val HTML_TAG_RE = Regex("<[^>]+>")
        private val MD_LINK_RE = Regex("\\[([^\\]]+)]\\((https?://[^)]+)\\)")
        private val RAW_URL_RE = Regex("https?://\\S+")
        private val MD_TABLE_SEP_RE = Regex("(?m)^\\s*\\|[-:\\s|]+\\|\\s*$")
        private val MD_HEADER_RE = Regex("(?m)^#{1,6}\\s*(.+)$")
        private val MD_BOLD_RE = Regex("(\\*\\*|__|~~|`)(.+?)\\1")
        private val MD_ITALIC_RE = Regex("(?<!\\*)\\*([^\\*\\n]+)\\*(?!\\*)")
        private val MD_BULLET_RE = Regex("(?m)^\\s*[-*+]\\s+")
    }
}

class GeminiCardChunker(
    private val profile: WatchCardLayoutProfile = WatchCardLayoutProfile()
) {
    fun chunk(
        sessionId: String,
        sanitizedText: String,
        destinations: List<ExtractedDestination>,
        origin: GeminiOrigin
    ): List<GeminiWatchCard> {
        val wrappedLines = wrapLines(sanitizedText, profile.maxCharsPerLine)
        if (wrappedLines.isEmpty()) return emptyList()

        val rawPages = wrappedLines.chunked(profile.maxBodyLinesPerCard)
        val totalRaw = rawPages.size
        val cappedPages = rawPages.take(profile.maxCardsPerAnswer)
        val truncated = (totalRaw - cappedPages.size).coerceAtLeast(0)

        return cappedPages.mapIndexed { idx, lines ->
            val adjustedLines = if (idx == cappedPages.lastIndex && truncated > 0) {
                lines.dropLast(1) + "[+$truncated trang trên ĐT]"
            } else lines

            GeminiWatchCard(
                sessionId = sessionId,
                pageIndex = idx + 1,
                totalPages = cappedPages.size,
                truncatedRemainingPages = truncated,
                headerTitle = "GEMINI (${idx + 1}/${cappedPages.size})",
                bodyLines = adjustedLines,
                fullSanitizedText = sanitizedText,
                destinations = if (idx == 0) destinations else emptyList(),
                sourceOrigin = origin
            )
        }
    }

    private fun wrapLines(text: String, maxCols: Int): List<String> {
        val out = mutableListOf<String>()
        for (paragraph in text.split('\n')) {
            val clean = paragraph.trim()
            if (clean.isEmpty()) continue
            var current = StringBuilder()
            var cols = 0
            for (word in clean.split(' ')) {
                if (word.isEmpty()) continue
                val wCols = visualWidth(word)
                if (cols == 0) {
                    if (wCols <= maxCols) {
                        current.append(word)
                        cols = wCols
                    } else {
                        out.addAll(hardWrapCodePoints(word, maxCols))
                    }
                } else if (cols + 1 + wCols <= maxCols) {
                    current.append(' ').append(word)
                    cols += 1 + wCols
                } else {
                    out.add(current.toString())
                    current = StringBuilder(word)
                    cols = wCols
                }
            }
            if (current.isNotEmpty()) out.add(current.toString())
        }
        return out
    }

    private fun hardWrapCodePoints(word: String, maxCols: Int): List<String> {
        val parts = mutableListOf<String>()
        val sb = StringBuilder()
        var cols = 0
        var i = 0
        while (i < word.length) {
            val cp = word.codePointAt(i)
            val cw = if (cp > 0x2600) profile.emojiWidthUnits else 1
            if (cols + cw > maxCols && sb.isNotEmpty()) {
                parts.add(sb.toString())
                sb.clear()
                cols = 0
            }
            sb.appendCodePoint(cp)
            cols += cw
            i += Character.charCount(cp)
        }
        if (sb.isNotEmpty()) parts.add(sb.toString())
        return parts
    }

    private fun visualWidth(s: String): Int {
        var cols = 0
        var i = 0
        while (i < s.length) {
            val cp = s.codePointAt(i)
            cols += if (cp > 0x2600) profile.emojiWidthUnits else 1
            i += Character.charCount(cp)
        }
        return cols
    }
}

class PoiEntityExtractor {
    fun extractTop3(rawMarkdown: String): List<ExtractedDestination> {
        val results = mutableListOf<ExtractedDestination>()

        COORD_RE.findAll(rawMarkdown).forEach { m ->
            val lat = m.groupValues[1].toDoubleOrNull() ?: return@forEach
            val lng = m.groupValues[2].toDoubleOrNull() ?: return@forEach
            if (lat in -90.0..90.0 && lng in -180.0..180.0) {
                results.add(ExtractedDestination("Tọa độ GPS", "$lat, $lng", lat, lng, null, 0.98f))
            }
        }
        MAPS_URL_RE.findAll(rawMarkdown).forEach { m ->
            results.add(ExtractedDestination("Liên kết Google Maps", m.value, null, null, m.value, 0.96f))
        }
        val boldNames = BOLD_NAME_RE.findAll(rawMarkdown).map { it.groupValues[1].trim() }.toList()
        VN_ADDRESS_RE.findAll(rawMarkdown).forEachIndexed { idx, m ->
            val addr = m.value.trim().trimEnd(',', '.', ';')
            val preferredName = boldNames.getOrNull(idx)?.takeIf { it.length in 3..42 }
                ?: addr.substringBefore(',').take(32)
            results.add(ExtractedDestination(preferredName, addr, null, null, null, 0.90f))
        }
        if (results.size < 3) {
            VN_POI_RE.findAll(rawMarkdown).forEach { m ->
                val name = m.value.trim().trimEnd(',', '.', ';')
                results.add(ExtractedDestination(name.take(36), name, null, null, null, 0.78f))
            }
        }

        return results
            .distinctBy { it.fullAddress.lowercase().take(28) }
            .sortedByDescending { it.confidence }
            .take(3)
    }

    companion object {
        private val COORD_RE = Regex("(-?\\d{1,2}\\.\\d{4,7})\\s*,\\s*(-?\\d{1,3}\\.\\d{4,7})")
        private val MAPS_URL_RE = Regex("https?://(?:maps\\.app\\.goo\\.gl/\\S+|(?:www\\.)?google\\.com/maps\\S+)")
        private val BOLD_NAME_RE = Regex("\\*\\*([^*\\n]{3,48})\\*\\*")
        private val VN_ADDRESS_RE = Regex(
            "(?i)(?:số\\s*)?\\d{1,4}(?:/\\d{1,3})?[A-Za-z]?\\s+(?:đường|phố|ngõ|hẻm|đại lộ|ql|dt)?\\s*[A-ZĐÀ-Ỹ][^.,;\\n]{3,42}(?:,\\s*(?:p\\.?|phường|q\\.?|quận|h\\.?|huyện|tx\\.?|tp\\.?|tỉnh)[^.,;\\n]{2,28}){1,3}"
        )
        private val VN_POI_RE = Regex(
            "(?i)(?:quán|tiệm|cà phê|coffee|cây xăng|trạm sạc|bệnh viện|nhà thuốc|gara|sửa xe|chợ|bến xe|sân bay)\\s+[A-ZĐÀ-Ỹ0-9][^.,;\\n]{2,36}"
        )
    }
}

class GeminiResponsePipeline(
    private val sanitizer: MarkdownWatchSanitizer = MarkdownWatchSanitizer(),
    private val chunker: GeminiCardChunker = GeminiCardChunker(),
    private val poiExtractor: PoiEntityExtractor = PoiEntityExtractor()
) {
    fun process(rawMarkdown: String, origin: GeminiOrigin): List<GeminiWatchCard> {
        val destinations = poiExtractor.extractTop3(rawMarkdown)
        val cleanText = sanitizer.sanitize(rawMarkdown)
        val sid = UUID.randomUUID().toString().take(8)
        return chunker.chunk(sid, cleanText, destinations, origin)
    }
}

class GeminiIntentActionRouter(
    private val poiExtractor: PoiEntityExtractor = PoiEntityExtractor()
) {
    fun routeUserUtterance(
        utterance: String,
        defaultMode: TravelMode = TravelMode.TWO_WHEELER
    ): List<OrchestratorCommand> {
        val text = utterance.trim()
        val commands = mutableListOf<OrchestratorCommand>()

        when {
            NEXT_RE.containsMatchIn(text) -> commands.add(OrchestratorCommand.MediaTransport(MediaAction.NEXT))
            PREV_RE.containsMatchIn(text) -> commands.add(OrchestratorCommand.MediaTransport(MediaAction.PREVIOUS))
            PAUSE_RE.containsMatchIn(text) -> commands.add(OrchestratorCommand.MediaTransport(MediaAction.PAUSE))
            PLAY_RE.containsMatchIn(text) -> commands.add(OrchestratorCommand.MediaTransport(MediaAction.PLAY))
        }

        NAV_CMD_RE.find(text)?.let { m ->
            val rawDest = m.groupValues[1].trim()
                .replace(Regex("(?i)\\s*(?:bằng\\s*(?:xe máy|ô tô|đi bộ|xe đạp)|và\\s*mở\\s*radar\\s*waze).*$"), "")
                .trim()
            val mode = when {
                Regex("(?i)ô tô|xe hơi|car").containsMatchIn(text) -> TravelMode.CAR
                Regex("(?i)đi bộ|walk").containsMatchIn(text) -> TravelMode.WALK
                Regex("(?i)xe đạp|bike|bicycle").containsMatchIn(text) -> TravelMode.BICYCLE
                else -> defaultMode
            }
            if (rawDest.length >= 2) {
                commands.add(OrchestratorCommand.StartNavigation(rawDest, mode, wakeWazeRadar = true))
            }
        } ?: run {
            if (commands.isEmpty()) {
                poiExtractor.extractTop3(text).firstOrNull()?.takeIf { it.confidence >= 0.88f }?.let { dest ->
                    commands.add(OrchestratorCommand.StartNavigation(dest.fullAddress, defaultMode, wakeWazeRadar = true))
                }
            }
        }

        when {
            TAB_LIST_RE.containsMatchIn(text) -> commands.add(OrchestratorCommand.SwitchCockpitTab(CockpitViewTab.STEP_AND_HAZARD_LIST))
            TAB_TURN_RE.containsMatchIn(text) -> commands.add(OrchestratorCommand.SwitchCockpitTab(CockpitViewTab.TURN_BY_TURN_FOCUS))
            TAB_MAP_RE.containsMatchIn(text) -> commands.add(OrchestratorCommand.SwitchCockpitTab(CockpitViewTab.MAP_GNAVI_WAZE))
        }
        return commands
    }

    companion object {
        private val NEXT_RE = Regex("(?i)(qua bài|bài tiếp|chuyển bài|next (?:song|track)|skip)")
        private val PREV_RE = Regex("(?i)(bài trước|lùi bài|quay lại bài|previous (?:song|track))")
        private val PAUSE_RE = Regex("(?i)(tạm dừng nhạc|dừng nhạc|tắt nhạc|pause music)")
        private val PLAY_RE = Regex("(?i)(mở nhạc lại|phát tiếp|tiếp tục nhạc|resume music|play music)")
        private val NAV_CMD_RE = Regex("(?i)(?:dẫn đường|chỉ đường|đi đến|tới|navigate to|drive to|ride to)\\s+(?:đến\\s+)?(.+)")
        private val TAB_LIST_RE = Regex("(?i)(danh sách rẽ|danh sách ngã rẽ|step list)")
        private val TAB_TURN_RE = Regex("(?i)(màn hình rẽ|tập trung rẽ|turn focus)")
        private val TAB_MAP_RE = Regex("(?i)(mở bản đồ|về bản đồ|map view)")
    }
}
