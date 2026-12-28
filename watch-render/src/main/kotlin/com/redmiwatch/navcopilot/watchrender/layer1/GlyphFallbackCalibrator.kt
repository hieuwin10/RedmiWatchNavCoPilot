package com.redmiwatch.navcopilot.watchrender.layer1

import com.redmiwatch.navcopilot.core.model.DispatchPriority
import com.redmiwatch.navcopilot.core.model.RenderedWatchTextCard
import com.redmiwatch.navcopilot.core.model.WatchCardScenario
import com.redmiwatch.navcopilot.core.model.WatchFontProfile
import java.text.BreakIterator
import java.util.Locale

/**
 * 3-tier glyph fallback registry protecting Redmi Watch 5 Lite (SiFli HyperOS RTOS)
 * against missing tofu boxes (□) across international, VN, and CN firmware builds.
 */
class GlyphFallbackRegistry {

    private val fallbackChains: Map<String, List<String>> = mapOf(
        // Leading spacer & bars
        "\u2800" to listOf("\u2800", "\u2007", " ."),
        "▓" to listOf("▓", "█", "#"),
        "░" to listOf("░", "▒", "-"),
        "█" to listOf("█", "▓", "#"),
        "▒" to listOf("▒", "░", "="),
        // Box drawing
        "┏" to listOf("┏", "┌", "+"),
        "┓" to listOf("┓", "┐", "+"),
        "┗" to listOf("┗", "└", "+"),
        "┛" to listOf("┛", "┘", "+"),
        "━" to listOf("━", "─", "-"),
        "┃" to listOf("┃", "│", "|"),
        "╭" to listOf("╭", "┌", "/"),
        "╮" to listOf("╮", "┐", "\\"),
        "╰" to listOf("╰", "└", "\\"),
        "╯" to listOf("╯", "┘", "/"),
        "─" to listOf("─", "-"),
        "│" to listOf("│", "|"),
        "┼" to listOf("┼", "+"),
        "┤" to listOf("┤", "+"),
        "├─" to listOf("├─", "+-"),
        // Direction arrows
        "⬅️" to listOf("⬅️", "◀", "<-"),
        "➡️" to listOf("➡️", "▶", "->"),
        "⬆️" to listOf("⬆️", "▲", "^"),
        "⬇️" to listOf("⬇️", "▼", "v"),
        "↗️" to listOf("↗️", "◥", "/^"),
        "↖️" to listOf("↖️", "◤", "^\\"),
        "↘️" to listOf("↘️", "◢", "\\v"),
        "↙️" to listOf("↙️", "◣", "v/"),
        "↩️" to listOf("↩️", "↶", "U<"),
        "🔄" to listOf("🔄", "(@)", "(O)"),
        "▫️" to listOf("▫️", "△", "_"),
        // Compact turn arrows used by Layer 1 clean notification cards
        "↱" to listOf("↱", "→", "->"),
        "↰" to listOf("↰", "←", "<-"),
        "↴" to listOf("↴", "↓", "v"),
        "↲" to listOf("↲", "↓", "v"),
        "↗" to listOf("↗", "/^"),
        "↖" to listOf("↖", "^\\"),
        "↩" to listOf("↩", "U<"),
        // Chromatic Gnavi x Waze color blocks & badges
        "🟦" to listOf("🟦", "■", "#"),
        "🟨" to listOf("🟨", "▣", "+"),
        "🟩" to listOf("🟩", "◆", "*"),
        "🟥" to listOf("🟥", "▲", "!"),
        "🟧" to listOf("🟧", "◈", "%"),
        "⬛" to listOf("⬛", "·", "."),
        "🔵" to listOf("🔵", "●", "O"),
        "⭕" to listOf("⭕", "◎", "L:"),
        "🛣️" to listOf("🛣️", "»", ">"),
        "📸" to listOf("📸", "[C]", "CAM"),
        "🚓" to listOf("🚓", "[P]", "CS"),
        "🟢" to listOf("🟢", "●", "*"),
        "🚨" to listOf("🚨", "[!]", "!"),
        "💥" to listOf("💥", "[TN]", "!"),
        "⚠️" to listOf("⚠️", "[!]", "!"),
        "🚙" to listOf("🚙", "[XD]", "X"),
        "🚗" to listOf("🚗", "[KET]", "K"),
        "🚧" to listOf("🚧", "[TR]", "#"),
        "🏁" to listOf("🏁", "[DICH]", "*")
    )

    private val heavyBoxTokens = setOf("┏", "┓", "┗", "┛", "━", "┃")
    private val roundCornerTokens = setOf("╭", "╮", "╰", "╯")
    private val shadeBlockTokens = setOf("▓", "░", "█", "▒")
    private val arrowEmojiTokens = setOf(
        "⬅️", "➡️", "⬆️", "⬇️", "↗️", "↖️", "↘️", "↙️", "↩️", "▫️",
        "↱", "↰", "↴", "↲", "↗", "↖", "↩"
    )
    private val colorBlockTokens = setOf(
        "🟦", "🟨", "🟩", "🟥", "🟧", "⬛", "🔵", "⭕", "🛣️", "📸", "🚓", "🟢",
        "🚨", "💥", "⚠️", "🚙", "🚗", "🚧", "🏁"
    )

    fun resolve(token: String, profile: WatchFontProfile): String {
        val chain = fallbackChains[token] ?: return sanitizeCustomString(token, profile)
        for (candidate in chain) {
            if (isCandidateSupported(candidate, profile)) return candidate
        }
        return chain.last()
    }

    private fun isCandidateSupported(candidate: String, profile: WatchFontProfile): Boolean {
        if (candidate == "\u2800" && !profile.supportBrailleBlank) return false
        if (candidate in heavyBoxTokens && !profile.supportHeavyBoxDrawing) return false
        if (candidate in roundCornerTokens && !profile.supportRoundCorners) return false
        if (candidate in shadeBlockTokens && !profile.supportShadeBlocks) return false
        if (candidate in arrowEmojiTokens && !profile.supportArrowEmojis) return false
        if (candidate in colorBlockTokens && !profile.supportColorBlockEmojis) return false
        return candidate.codePoints().noneMatch { it in profile.blockedCodepoints }
    }

    fun sanitizeCustomString(text: String, profile: WatchFontProfile): String {
        if (profile.blockedCodepoints.isEmpty() &&
            profile.supportColorBlockEmojis &&
            profile.supportArrowEmojis &&
            profile.supportHeavyBoxDrawing &&
            profile.supportRoundCorners &&
            profile.supportShadeBlocks &&
            profile.supportBrailleBlank
        ) {
            return text
        }
        val sb = StringBuilder(text.length)
        val it = BreakIterator.getCharacterInstance(Locale("vi", "VN"))
        it.setText(text)
        var start = it.first()
        var end = it.next()
        while (end != BreakIterator.DONE) {
            val cluster = text.substring(start, end)
            if (fallbackChains.containsKey(cluster)) {
                sb.append(resolve(cluster, profile))
            } else {
                val blocked = cluster.codePoints().anyMatch { cp -> cp in profile.blockedCodepoints }
                sb.append(if (blocked) "?" else cluster)
            }
            start = end
            end = it.next()
        }
        return sb.toString()
    }
}

/**
 * Estimates line widths in virtual pixels (vpx) for MiSans 24px on Redmi Watch 5 Lite (W_safe = 348 vpx).
 */
class WatchLineWrapCalculator {

    fun measureVirtualPx(text: String): Int {
        var totalVpx = 0
        val it = BreakIterator.getCharacterInstance(Locale("vi", "VN"))
        it.setText(text)
        var start = it.first()
        var end = it.next()
        while (end != BreakIterator.DONE) {
            val cluster = text.substring(start, end)
            totalVpx += estimateClusterWidthVpx(cluster)
            start = end
            end = it.next()
        }
        return totalVpx
    }

    private fun estimateClusterWidthVpx(cluster: String): Int {
        val firstCp = cluster.codePointAt(0)
        return when {
            cluster.contains("\uFE0F") || firstCp >= 0x1F300 || firstCp in 0x2B00..0x2BFF -> 27
            firstCp in 0x2500..0x259F -> 19
            firstCp == 0x2800 || firstCp == 0x2007 -> 15
            cluster in setOf(" ", ".", ",", ":", ";", "!", "|", "i", "l", "I", "1", "·") -> 8
            cluster in setOf("W", "M", "Đ", "Ư", "Ơ") -> 18
            else -> 15
        }
    }

    fun fitSingleLine(text: String, maxVpx: Int): String {
        if (measureVirtualPx(text) <= maxVpx) return text
        val ellipsis = "…"
        val targetVpx = (maxVpx - estimateClusterWidthVpx(ellipsis)).coerceAtLeast(0)
        val sb = StringBuilder()
        var acc = 0
        val it = BreakIterator.getCharacterInstance(Locale("vi", "VN"))
        it.setText(text)
        var start = it.first()
        var end = it.next()
        while (end != BreakIterator.DONE) {
            val cluster = text.substring(start, end)
            val w = estimateClusterWidthVpx(cluster)
            if (acc + w > targetVpx) break
            sb.append(cluster)
            acc += w
            start = end
            end = it.next()
        }
        return sb.append(ellipsis).toString()
    }

    fun wrapParagraph(text: String, maxVpx: Int, maxLines: Int): List<String> {
        val cleaned = text.trim()
        if (cleaned.isEmpty() || maxLines <= 0) return emptyList()
        val words = cleaned.split(Regex("\\s+"))
        val lines = mutableListOf<String>()
        var currentLine = StringBuilder()

        for (word in words) {
            val candidate = if (currentLine.isEmpty()) word else "$currentLine $word"
            if (measureVirtualPx(candidate) <= maxVpx) {
                currentLine = StringBuilder(candidate)
            } else {
                if (currentLine.isNotEmpty()) {
                    lines.add(currentLine.toString())
                    if (lines.size == maxLines) {
                        lines[maxLines - 1] = fitSingleLine("${lines[maxLines - 1]} $word", maxVpx)
                        return lines
                    }
                }
                currentLine = StringBuilder(fitSingleLine(word, maxVpx))
            }
        }
        if (currentLine.isNotEmpty() && lines.size < maxLines) {
            lines.add(currentLine.toString())
        }
        return lines
    }
}

/**
 * Generates the 5-card calibration suite used in the USB Bench Lab to detect tofu boxes
 * and verify line-wrap widths on Redmi Watch 5 Lite stock Mi Fitness.
 */
object GlyphCalibrationSuite {

    const val TOTAL_CARDS = 5

    fun buildCard(stepIndex: Int): RenderedWatchTextCard = when (stepIndex.coerceIn(1, TOTAL_CARDS)) {
        1 -> RenderedWatchTextCard(
            title = "TEST FONT 1/5 • KHUNG",
            bodyLines = listOf(
                "A: [┏━┓┃┗┛]",
                "B: [╭─╮│╰╯]",
                "C: [+--+|]",
                "Đánh dấu mục nào có ô □"
            ),
            scenario = WatchCardScenario.STANDARD_MANEUVER,
            priority = DispatchPriority.MILESTONE_NORMAL
        )
        2 -> RenderedWatchTextCard(
            title = "TEST FONT 2/5 • TIẾN ĐỘ",
            bodyLines = listOf(
                "A: [▓▓▓░░░] 150m",
                "B: [███▒▒▒] 150m",
                "C: [###---] 150m",
                "\u2800<- Braille pad đầu dòng",
                "\u2007<- Figure space"
            ),
            scenario = WatchCardScenario.STANDARD_MANEUVER,
            priority = DispatchPriority.MILESTONE_NORMAL
        )
        3 -> RenderedWatchTextCard(
            title = "TEST FONT 3/5 • MŨI TÊN",
            bodyLines = listOf(
                "A: [⬅️│⬆️│➡️│↗️│↖️]",
                "B: [◀|▲|▶|◥|◤]",
                "C: [<-|^|->|/^|^\\]",
                "Làn: [⬅️│⬆️│▫️]"
            ),
            scenario = WatchCardScenario.STANDARD_MANEUVER,
            priority = DispatchPriority.MILESTONE_NORMAL
        )
        4 -> RenderedWatchTextCard(
            title = "TEST FONT 4/5 • THƯỚC ĐO",
            bodyLines = listOf(
                "123456789012345678901234",
                "ABCDEFGHIJKLMNOPQRSTUVWX",
                "▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓",
                "Nhập số cột cuối cùng vừa 1 dòng"
            ),
            scenario = WatchCardScenario.STANDARD_MANEUVER,
            priority = DispatchPriority.MILESTONE_NORMAL
        )
        else -> RenderedWatchTextCard(
            title = "TEST FONT 5/5 • MÀU GNAVI",
            bodyLines = listOf(
                "A: 🟦🟨🟩🟥🟧⬛🔵",
                "B: ⭕50 🔵29km/h 🟢",
                "C: 🛣️📸🚓↱↰🔄",
                "Có □ -> Tắt khối màu!"
            ),
            scenario = WatchCardScenario.STANDARD_MANEUVER,
            priority = DispatchPriority.MILESTONE_NORMAL
        )
    }

    fun applyTofuFailure(profile: WatchFontProfile, failedTokenGroup: String): WatchFontProfile =
        when (failedTokenGroup) {
            "HEAVY_BOX" -> profile.copy(supportHeavyBoxDrawing = false)
            "ROUND_CORNERS" -> profile.copy(supportRoundCorners = false)
            "SHADE_BLOCKS" -> profile.copy(supportShadeBlocks = false)
            "BRAILLE_BLANK" -> profile.copy(supportBrailleBlank = false)
            "ARROW_EMOJIS" -> profile.copy(supportArrowEmojis = false)
            "COLOR_BLOCKS" -> profile.copy(supportColorBlockEmojis = false)
            else -> profile
        }
}
