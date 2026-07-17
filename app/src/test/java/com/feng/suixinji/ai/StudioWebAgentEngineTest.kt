package com.feng.suixinji.ai

import com.feng.suixinji.web.EvidenceBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StudioWebAgentEngineTest {
    @Test
    fun plannedQueriesSurviveCodeFencesAndSurroundingProse() {
        val raw = """
            好的，以下是查询词：
            ```json
            {"queries":["老乡鸡 IPO 终止 原因","老乡鸡 上交所 撤回"]}
            ```
        """.trimIndent()

        assertEquals(
            listOf("老乡鸡 IPO 终止 原因", "老乡鸡 上交所 撤回"),
            StudioWebAgentEngine.parsePlannedQueries(raw),
        )
    }

    @Test
    fun plannedQueriesAcceptBareArrayAndDeduplicate() {
        val raw = """["compose 手写笔", "compose 手写笔", "  "]"""

        assertEquals(listOf("compose 手写笔"), StudioWebAgentEngine.parsePlannedQueries(raw))
    }

    @Test
    fun plannedQueriesReturnEmptyForUnparseableText() {
        assertTrue(StudioWebAgentEngine.parsePlannedQueries("我无法回答这个问题。").isEmpty())
    }

    @Test
    fun plannedImageQueriesParseImagesFieldAndDeduplicate() {
        val raw = """{"queries":["东京 旅游攻略"],"images":["东京","大阪","东京"," "]}"""

        assertEquals(
            listOf("东京", "大阪"),
            StudioWebAgentEngine.parsePlannedImageQueries(raw),
        )
    }

    @Test
    fun plannedImageQueriesReturnEmptyWhenFieldMissingOrUnparseable() {
        assertTrue(StudioWebAgentEngine.parsePlannedImageQueries("""{"queries":["a"]}""").isEmpty())
        assertTrue(StudioWebAgentEngine.parsePlannedImageQueries("不适合配图。").isEmpty())
    }

    @Test
    fun sourceSelectionParsesReadAndRefineFields() {
        val raw = """{"read":["src_a1b2c3d4e5f60718"],"queries":["老乡鸡 招股说明书"]}"""

        val selection = StudioWebAgentEngine.parseSourceSelection(raw)

        assertEquals(listOf("src_a1b2c3d4e5f60718"), selection.readIds)
        assertEquals(listOf("老乡鸡 招股说明书"), selection.refineQueries)
    }

    @Test
    fun sourceSelectionSalvagesIdsFromBrokenJson()  {
        val raw = "我选择 src_a1b2c3d4e5f60718 和 src_ffeeddccbbaa0099，它们最权威"

        val selection = StudioWebAgentEngine.parseSourceSelection(raw)

        assertEquals(listOf("src_a1b2c3d4e5f60718", "src_ffeeddccbbaa0099"), selection.readIds)
        assertTrue(selection.refineQueries.isEmpty())
    }

    @Test
    fun evidenceBlocksPreferKeywordMatchesButKeepDocumentOrder() {
        val blocks = (0 until 6).map { index ->
            EvidenceBlock(
                id = "b$index",
                sourceId = "src_x",
                index = index,
                heading = null,
                text = if (index == 1 || index == 4) "老乡鸡 终止上市 的报道细节 $index" else "无关内容 $index",
                charStart = 0,
                charEnd = 10,
            )
        }

        val picked = StudioWebAgentEngine.selectEvidenceBlocks(blocks, listOf("老乡鸡", "终止上市"), 3)

        assertEquals(listOf("b0", "b1", "b4"), picked.map { it.id })
    }

    @Test
    fun evidenceKeywordsSplitQueriesAndDropShortTokens() {
        val keywords = StudioWebAgentEngine.evidenceKeywords(
            question = "why老乡鸡 IPO失败",
            queries = listOf("老乡鸡 IPO 终止 原因"),
        )

        assertTrue(keywords.contains("老乡鸡"))
        assertTrue(keywords.contains("IPO"))
        assertTrue(keywords.contains("原因"))
        assertTrue(keywords.none { it.length < 2 })
    }
}
