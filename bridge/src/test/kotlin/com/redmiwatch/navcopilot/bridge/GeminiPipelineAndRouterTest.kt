package com.redmiwatch.navcopilot.bridge

import com.redmiwatch.navcopilot.bridge.gemini.GeminiCardChunker
import com.redmiwatch.navcopilot.bridge.gemini.GeminiIntentActionRouter
import com.redmiwatch.navcopilot.bridge.gemini.GeminiResponsePipeline
import com.redmiwatch.navcopilot.bridge.gemini.MarkdownWatchSanitizer
import com.redmiwatch.navcopilot.bridge.gemini.PoiEntityExtractor
import com.redmiwatch.navcopilot.core.model.GeminiOrigin
import com.redmiwatch.navcopilot.core.model.MediaAction
import com.redmiwatch.navcopilot.core.model.OrchestratorCommand
import com.redmiwatch.navcopilot.core.model.TravelMode
import com.redmiwatch.navcopilot.core.model.WatchCardLayoutProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiPipelineAndRouterTest {

    @Test
    fun sanitizerStripsMarkdownUrlsHtmlAndCodeBlocks() {
        val raw = """
            ## Gợi ý quán ăn
            **Phở Hòa** rất ngon! Xem tại [Google](https://maps.app.goo.gl/abc123) hoặc https://example.com
            ```kotlin
            val x = 1
            ```
            <b>Mở cửa 6h</b>
        """.trimIndent()
        val clean = MarkdownWatchSanitizer().sanitize(raw)
        assertFalse(clean.contains("**"))
        assertFalse(clean.contains("https://"))
        assertFalse(clean.contains("<b>"))
        assertTrue(clean.contains("Phở Hòa"))
        assertTrue(clean.contains("[Mã code]"))
    }

    @Test
    fun chunkerCapsPagesAtMaxCardsAndMarksTruncation() {
        val longText = (1..40).joinToString(" ") { "TừThứ$it dài vừa đủ để xuống dòng nhiều lần." }
        val chunker = GeminiCardChunker(
            WatchCardLayoutProfile(maxCharsPerLine = 22, maxBodyLinesPerCard = 3, maxCardsPerAnswer = 5)
        )
        val cards = chunker.chunk("sid1", longText, emptyList(), GeminiOrigin.NOTIFICATION_BARD)
        assertEquals(5, cards.size)
        assertTrue(cards.last().truncatedRemainingPages > 0)
        assertTrue(cards.last().bodyLines.last().contains("trang trên ĐT"))
    }

    @Test
    fun poiExtractorFindsCoordinatesLinksAndVietnameseAddresses() {
        val md = "Gợi ý **Phở Hòa Pasteur**: 260C Đường Pasteur, Phường 8, Quận 3. Hoặc 10.776889, 106.700806"
        val pois = PoiEntityExtractor().extractTop3(md)
        assertTrue(pois.isNotEmpty())
        assertTrue(pois.any { it.latitude != null && it.longitude != null })
        assertTrue(pois.any { it.fullAddress.contains("Pasteur") })

        val pipelineCards = GeminiResponsePipeline().process(md, GeminiOrigin.NOTIFICATION_GOOGLE_APP)
        assertTrue(pipelineCards.isNotEmpty())
        assertTrue(pipelineCards.first().destinations.isNotEmpty())
    }

    @Test
    fun intentRouterParsesCrossAppMediaAndNavigationCommands() {
        val router = GeminiIntentActionRouter()
        val cmds = router.routeUserUtterance("Qua bài tiếp theo rồi chỉ đường Chợ Bến Thành bằng ô tô")
        assertTrue(cmds.any { it is OrchestratorCommand.MediaTransport && it.action == MediaAction.NEXT })
        val navCmd = cmds.filterIsInstance<OrchestratorCommand.StartNavigation>().firstOrNull()
        assertTrue(navCmd != null)
        assertEquals(TravelMode.CAR, navCmd!!.mode)
        assertTrue(navCmd.query.contains("Chợ Bến Thành"))
    }
}
