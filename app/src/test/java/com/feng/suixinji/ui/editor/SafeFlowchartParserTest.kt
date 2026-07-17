package com.feng.suixinji.ui.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SafeFlowchartParserTest {
    @Test
    fun parsesCommonMermaidFlowchartShapesEdgesAndDirection() {
        val result = SafeFlowchartParser.parse(
            """
                flowchart LR
                A[输入] --> B{有效?}
                B -->|是| C([完成])
                B -.->|否| D(重试)
            """.trimIndent(),
            fenceLanguage = "mermaid",
        )

        assertTrue(result is FlowchartParseResult.Success)
        val diagram = (result as FlowchartParseResult.Success).diagram
        assertEquals(FlowchartDirection.LeftRight, diagram.direction)
        assertEquals(4, diagram.nodes.size)
        assertEquals(3, diagram.edges.size)
        assertEquals(FlowchartNodeShape.Diamond, diagram.nodes.single { it.id == "B" }.shape)
        assertEquals(FlowchartNodeShape.Ellipse, diagram.nodes.single { it.id == "C" }.shape)
        assertEquals(FlowchartNodeShape.Rounded, diagram.nodes.single { it.id == "D" }.shape)
        assertEquals("是", diagram.edges.single { it.to == "C" }.label)
        assertEquals(FlowchartEdgeStyle.Dashed, diagram.edges.single { it.to == "D" }.style)
        assertTrue(diagram.width > diagram.height)
    }

    @Test
    fun flowchartFenceAcceptsDirectionOnlyHeaderAndChainedEdges() {
        val result = SafeFlowchartParser.parse(
            """
                TD
                A --> B --> C
            """.trimIndent(),
            fenceLanguage = "flowchart",
        ) as FlowchartParseResult.Success

        assertEquals(FlowchartDirection.TopDown, result.diagram.direction)
        assertEquals(listOf("A", "B", "C"), result.diagram.nodes.map { it.id })
        assertEquals(2, result.diagram.edges.size)
        assertTrue(result.diagram.height > result.diagram.width / 2f)
    }

    @Test
    fun rejectsInteractiveDirectivesInsteadOfExecutingThem() {
        val result = SafeFlowchartParser.parse(
            """
                flowchart TD
                A --> B
                click A "javascript:alert(1)"
            """.trimIndent(),
        )

        assertTrue(result is FlowchartParseResult.Failure)
        assertTrue((result as FlowchartParseResult.Failure).message.contains("禁用"))
    }

    @Test
    fun stripsHtmlTagsAndKeepsSafeTextOnly() {
        val result = SafeFlowchartParser.parse(
            """
                flowchart TD
                A["第一行<br/>第二行<script>alert(1)</script>"] --> B[完成]
            """.trimIndent(),
        ) as FlowchartParseResult.Success

        val label = result.diagram.nodes.single { it.id == "A" }.label
        assertTrue(label.contains("第一行\n第二行"))
        assertTrue(label.contains("alert(1)"))
        assertFalse(label.contains("<"))
        assertFalse(label.contains(">"))
    }

    @Test
    fun cyclicGraphStillProducesFiniteLayout() {
        val result = SafeFlowchartParser.parse(
            """
                graph TD
                A --> B
                B --> C
                C --> A
            """.trimIndent(),
        ) as FlowchartParseResult.Success

        assertEquals(3, result.diagram.nodes.size)
        assertEquals(3, result.diagram.edges.size)
        assertTrue(result.diagram.width.isFinite())
        assertTrue(result.diagram.height.isFinite())
        assertTrue(result.diagram.edges.all { edge -> edge.points.all { it.x.isFinite() && it.y.isFinite() } })
    }

    @Test
    fun safelyIgnoresSubgraphWrappersAndLocalDirection() {
        val result = SafeFlowchartParser.parse(
            """
                flowchart LR
                subgraph groupA [处理阶段]
                  direction TB
                  A[输入] --> B[处理]
                end
                B --> C[输出]
            """.trimIndent(),
        ) as FlowchartParseResult.Success

        assertEquals(FlowchartDirection.LeftRight, result.diagram.direction)
        assertEquals(listOf("A", "B", "C"), result.diagram.nodes.map { it.id })
        assertEquals(2, result.diagram.edges.size)
    }

    @Test
    fun markdownEngineClassifiesOnlyMermaidAndFlowchartFencesAsDiagrams() {
        val markdown = """
            ```mermaid
            flowchart TD
            A --> B
            ```

            ```kotlin
            val value = 1
            ```
        """.trimIndent()

        val blocks = IncrementalMarkdownEngine().update(markdown, streaming = false).blocks
        assertEquals(1, blocks.filterIsInstance<MarkdownRenderBlock.FlowchartBlock>().size)
        assertEquals(1, blocks.filterIsInstance<MarkdownRenderBlock.CodeBlock>().size)
        assertEquals(
            "flowchart",
            markdownBlockContentType(blocks.filterIsInstance<MarkdownRenderBlock.FlowchartBlock>().single()),
        )
    }

    @Test
    fun fenceLanguageNormalizationSupportsCommonInfoStrings() {
        assertTrue(isFlowchartFence("mermaid"))
        assertTrue(isFlowchartFence("flowchart title=example"))
        assertTrue(isFlowchartFence("{.mermaid}"))
        assertFalse(isFlowchartFence("javascript"))
    }
}
