package com.feng.suixinji.ui.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.system.measureNanoTime

class IncrementalMarkdownEngineTest {
    @Test
    fun characterChunksProduceTheSameFinalTreeAsOneShotParsing() {
        val markdown = """
            # 流式标题

            普通段落含 **粗体**、*斜体* 与 [链接](https://example.com/a?b=1).

            - 项目一
            - [x] 已完成

            | 项目 | 表达式 |
            | :--- | ---: |
            | a \| b | `x|y` |

            ~~~~kotlin
            val answer = 42
            ~~~~
        """.trimIndent()

        val expected = IncrementalMarkdownEngine().update(markdown, streaming = false)
        val engine = IncrementalMarkdownEngine()
        engine.beginStream()
        markdown.forEach { engine.appendChunk(it.toString()) }
        val actual = engine.finishStream()

        assertEquals(expected.blocks, actual.blocks)
    }

    @Test
    fun committedPrefixBlocksRetainObjectIdentity() {
        val engine = IncrementalMarkdownEngine()
        engine.beginStream()
        val before = engine.appendChunk("# 标题\n\n第一段。\n\n")
        val after = engine.appendChunk("第二段正在生成")

        assertTrue(before.blocks.size >= 2)
        assertSame(before.blocks[0], after.blocks[0])
        assertSame(before.blocks[1], after.blocks[1])
    }

    @Test
    fun escapedAndCodePipesDoNotCreateExtraColumns() {
        val markdown = """
            | 名称 | 表达式 |
            | :--- | ---: |
            | a \| b | `x|y` |
        """.trimIndent()
        val table = IncrementalMarkdownEngine().update(markdown, false).blocks
            .filterIsInstance<MarkdownRenderBlock.TableBlock>()
            .single()

        assertEquals(2, table.header.size)
        assertEquals(2, table.rows.single().size)
        assertEquals("a | b", table.rows[0][0].plainText)
        assertEquals("x|y", table.rows[0][1].plainText)
        assertEquals(MarkdownColumnAlignment.Left, table.alignments[0])
        assertEquals(MarkdownColumnAlignment.Right, table.alignments[1])
    }

    @Test
    fun incompleteTailRowDoesNotChangeWidthRevision() {
        val engine = IncrementalMarkdownEngine()
        engine.beginStream()
        val settled = engine.appendChunk(
            "| 名称 | 说明 |\n| --- | --- |\n| A | short |\n",
        ).blocks.filterIsInstance<MarkdownRenderBlock.TableBlock>().single()
        val open = engine.appendChunk("| B | a very long streaming cell")
            .blocks.filterIsInstance<MarkdownRenderBlock.TableBlock>().single()

        assertEquals(settled.widthRevision, open.widthRevision)
        val committed = engine.appendChunk(" |\n")
            .blocks.filterIsInstance<MarkdownRenderBlock.TableBlock>().single()
        assertNotEquals(open.widthRevision, committed.widthRevision)
    }

    @Test
    fun fiftyThousandCharactersStayWithinInteractiveBatchLatency() {
        val markdown = buildString {
            repeat(600) { section ->
                append("## Section ").append(section).append('\n')
                append("这是一段用于验证增量解析的中文说明，包含 **重点**、数字 ")
                    .append(section).append(" 和 https://example.com/item/").append(section).append("。\n\n")
                if (section == 300) {
                    append("| 编号 | 状态 | 详细说明 |\n| ---: | :---: | --- |\n")
                    repeat(20) { row ->
                        append("| ").append(row).append(" | 完成 | 表格行内容 ").append(row).append(" |\n")
                    }
                    append('\n')
                }
            }
        }
        val engine = IncrementalMarkdownEngine()
        engine.beginStream()
        val samples = ArrayList<Long>(markdown.length / 32 + 1)
        markdown.chunked(32).forEach { chunk ->
            samples += measureNanoTime { engine.appendChunk(chunk) }
        }
        val final = engine.finishStream()
        val sorted = samples.sorted()
        val p95Ms = sorted[(sorted.lastIndex * .95f).toInt()] / 1_000_000.0
        val averageMs = samples.average() / 1_000_000.0
        println(
            "IncrementalMarkdown benchmark chars=${markdown.length}, batches=${samples.size}, " +
                "avgMs=$averageMs, p95Ms=$p95Ms",
        )

        assertTrue(final.blocks.isNotEmpty())
        // This is a regression guard, not a device benchmark: CI/desktop scheduling is noisy.
        // Pixel frame/JankStats verification remains the release gate.
        assertTrue("p95 append took ${p95Ms}ms", p95Ms < 20.0)
    }
}
