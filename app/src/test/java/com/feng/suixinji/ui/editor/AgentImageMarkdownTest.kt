package com.feng.suixinji.ui.editor

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 回答配图占位符必须以带链接的 span 到达渲染层，否则 UI 只剩 alt 文本。
 * 注意：独立成段的 ![alt](url) 会被解析为块级 Figure（不是行内 Image），
 * 引擎必须把 Figure.imageUrl 映射进 span.link。
 */
class AgentImageMarkdownTest {
    private fun spansOf(markdown: String): List<MarkdownSpan> {
        val engine = IncrementalMarkdownEngine()
        engine.beginStream()
        engine.appendChunk(markdown)
        val snapshot = engine.finishStream()
        return snapshot.blocks.flatMap { block ->
            when (block) {
                is MarkdownRenderBlock.ParagraphBlock -> block.inline.spans
                else -> emptyList()
            }
        }
    }

    @Test
    fun standaloneMultiUrlImageResolvedFigureKeepsLink() {
        val spans = spansOf(
            "东京很美。\n\n![东京塔](image_resolved:https://a.example/x.jpg|https://b.example/y.jpg)\n\n完。",
        )
        val links = spans.map { "text=${it.text} link=${it.link}" }
        assertTrue(
            "expected an image_resolved link, got: $links",
            spans.any { it.link.orEmpty().startsWith("image_resolved:") },
        )
    }

    @Test
    fun standalonePlainHttpsFigureKeepsLink() {
        val spans = spansOf("![东京塔](https://a.example/x.jpg)")
        val links = spans.map { "text=${it.text} link=${it.link}" }
        assertTrue(
            "expected an https image link, got: $links",
            spans.any { it.link.orEmpty().startsWith("https://") },
        )
    }

    @Test
    fun inlineImageKeepsLink() {
        val spans = spansOf("行内 ![行内图](https://b.example/y.jpg) 混排。")
        val links = spans.map { "text=${it.text} link=${it.link}" }
        assertTrue(
            "expected an https image link, got: $links",
            spans.any { it.link.orEmpty().startsWith("https://") },
        )
    }
}
