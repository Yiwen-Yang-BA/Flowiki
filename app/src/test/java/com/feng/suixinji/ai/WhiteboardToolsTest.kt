package com.feng.suixinji.ai

import com.feng.suixinji.ui.editor.InkElement
import com.feng.suixinji.ui.editor.FormulaElement
import com.feng.suixinji.ui.editor.LEGACY_HIGHLIGHTER_BRUSH_ID
import com.feng.suixinji.ui.editor.ShapeElement
import com.feng.suixinji.ui.editor.StickerElement
import com.feng.suixinji.ui.editor.StickyNoteElement
import com.feng.suixinji.ui.editor.TextElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.json.JSONObject

class WhiteboardToolsTest {

    private fun call(name: String, argsJson: String) = AiToolCall(id = "tc_$name", name = name, argumentsJson = argsJson)

    @Test
    fun addRectangleProducesShapeWithHandleAndFrame() {
        val scene = WhiteboardScene()
        val out = WhiteboardTools.apply(scene, call("add_rectangle", """{"x":120,"y":200,"w":200,"h":90}"""))

        assertFalse(out.isError)
        assertTrue("结果应包含句柄 rect_1", out.content.contains("rect_1"))
        val shape = scene.snapshot().filterIsInstance<ShapeElement>().single()
        assertTrue("持久化元素 id 不应复用 agent 句柄", shape.id != "rect_1")
        assertEquals("rectangle", shape.shape)
        assertEquals(120f, shape.frame.left)
        assertEquals(200f, shape.frame.top)
        assertEquals(200f, shape.frame.width)
        assertEquals(90f, shape.frame.height)
    }

    @Test
    fun boxWithTextAlsoAddsCenteredLabel() {
        val scene = WhiteboardScene()
        val out = WhiteboardTools.apply(
            scene,
            call("add_ellipse", """{"x":0,"y":0,"w":200,"h":100,"text":"开始"}"""),
        )

        assertFalse(out.content, out.isError)
        val elements = scene.snapshot()
        val ellipse = elements.filterIsInstance<ShapeElement>().single()
        assertEquals("ellipse", ellipse.shape)
        val label = elements.filterIsInstance<TextElement>().single()
        assertEquals("开始", label.text)
        // 标签中心应落在椭圆中心附近
        assertTrue(label.frame.centerX in 60f..140f)
        assertTrue(label.frame.centerY in 30f..70f)
    }

    @Test
    fun addTextKeepsPlainChineseAndCoordinateNotationAsText() {
        val scene = WhiteboardScene()
        val source = "点 x(B,L,D) 的中文说明"
        val args = JSONObject().put("x", 24).put("y", 36).put("text", source)

        val out = WhiteboardTools.apply(scene, call("add_text", args.toString()))

        assertFalse(out.content, out.isError)
        assertEquals(source, scene.snapshot().filterIsInstance<TextElement>().single().text)
        assertTrue(scene.snapshot().filterIsInstance<FormulaElement>().isEmpty())
    }

    @Test
    fun consecutiveAgentRunsUseUniqueDocumentIdsSoEditorMergeKeepsBothTexts() {
        val firstRun = WhiteboardScene(pageId = "page")
        val secondRun = WhiteboardScene(pageId = "page")

        val first = WhiteboardTools.apply(
            firstRun,
            call("add_text", JSONObject().put("x", 10).put("y", 20).put("text", "第一次").toString()),
        )
        val second = WhiteboardTools.apply(
            secondRun,
            call("add_text", JSONObject().put("x", 10).put("y", 80).put("text", "第二次").toString()),
        )

        assertFalse(first.content, first.isError)
        assertFalse(second.content, second.isError)
        val existing = firstRun.snapshot()
        val fresh = secondRun.snapshot().filter { candidate -> existing.none { it.id == candidate.id } }
        assertEquals("编辑器按 id 去重时第二次文字不能被丢弃", 1, fresh.size)
        assertTrue(existing.single().id != fresh.single().id)
    }

    @Test
    fun addTextWithPureLatexAutomaticallyCreatesFormulaElement() {
        val scene = WhiteboardScene()
        val args = JSONObject()
            .put("x", 40)
            .put("y", 80)
            .put("text", "\$\\frac{-b\\pm\\sqrt{b^2-4ac}}{2a}\$")

        val out = WhiteboardTools.apply(scene, call("add_text", args.toString()))

        assertFalse(out.isError)
        assertTrue(scene.snapshot().filterIsInstance<TextElement>().isEmpty())
        val formula = scene.snapshot().filterIsInstance<FormulaElement>().single()
        assertEquals("\\frac{-b\\pm\\sqrt{b^2-4ac}}{2a}", formula.latex)
        assertTrue(formula.id.isNotBlank())
    }

    @Test
    fun shapeRichLabelSplitsLiteralNewlineTextAndFormula() {
        val scene = WhiteboardScene()
        val args = JSONObject()
            .put("x", 20)
            .put("y", 30)
            .put("w", 180)
            .put("h", 90)
            // 这里故意传字面量反斜杠+n，模拟模型的双重转义。
            .put("text", "原始数据\\n\$X \\in \\mathbb{R}^{N \\times d}\$")

        val out = WhiteboardTools.apply(scene, call("add_rectangle", args.toString()))

        assertFalse(out.isError)
        val text = scene.snapshot().filterIsInstance<TextElement>().single()
        assertEquals("原始数据", text.text)
        val formula = scene.snapshot().filterIsInstance<FormulaElement>().single()
        assertEquals("X \\in \\mathbb{R}^{N \\times d}", formula.latex)
        assertFalse(formula.latex.contains('$'))
        val shape = scene.snapshot().filterIsInstance<ShapeElement>().single()
        assertTrue(formula.frame.top >= shape.frame.top)
        assertTrue(formula.frame.bottom <= shape.frame.bottom)
    }

    @Test
    fun escapedLineBreakNormalizationDoesNotCorruptNabla() {
        val scene = WhiteboardScene()
        val args = JSONObject().put("x", 0).put("y", 0).put("text", "\$\\nabla f\$")

        WhiteboardTools.apply(scene, call("add_text", args.toString()))

        val formula = scene.snapshot().filterIsInstance<FormulaElement>().single()
        assertEquals("\\nabla f", formula.latex)
        assertFalse(formula.latex.contains('\n'))
    }

    @Test
    fun escapedLineBreakNormalizationPreservesArbitraryNCommand() {
        val scene = WhiteboardScene()
        val latex = "\\newcommand{\\R}{\\mathbb{R}} \\R"
        val args = JSONObject().put("x", 0).put("y", 0).put("text", "\$$latex\$")

        WhiteboardTools.apply(scene, call("add_text", args.toString()))

        assertEquals(latex, scene.snapshot().filterIsInstance<FormulaElement>().single().latex)
    }

    @Test
    fun explicitFormulaToolAlsoStripsMarkdownMathDelimiters() {
        val scene = WhiteboardScene()
        val args = JSONObject().put("x", 0).put("y", 0).put("latex", "\$\$E=mc^2\$\$")

        WhiteboardTools.apply(scene, call("add_formula", args.toString()))

        assertEquals("E=mc^2", scene.snapshot().filterIsInstance<FormulaElement>().single().latex)
    }

    @Test
    fun allThreeDimensionalToolsProduceTransparent3dShapes() {
        val tools = listOf(
            "add_cuboid" to "cuboid",
            "add_sphere" to "sphere",
            "add_cylinder" to "cylinder",
            "add_cone" to "cone",
        )
        tools.forEach { (tool, expectedShape) ->
            val scene = WhiteboardScene()
            val args = JSONObject()
                .put("x", 10)
                .put("y", 20)
                .put("w", 180)
                .put("h", 140)
                .put("stroke_color", "紫")
                .put("fill_color", "红")

            val out = WhiteboardTools.apply(scene, call(tool, args.toString()))

            assertFalse("$tool 应执行成功", out.isError)
            val shape = scene.snapshot().filterIsInstance<ShapeElement>().single()
            assertEquals(expectedShape, shape.shape)
            assertEquals("3d", shape.dimension)
            assertEquals("3D 线框不应保留矩形填充", null, shape.fillColor)
            assertEquals(0xFF8E24AAL, shape.strokeColor)
            assertTrue(tool in WhiteboardTools.NAMES)
            assertTrue(WhiteboardTools.TOOLS.any { it.name == tool })
        }
    }

    @Test
    fun sceneDescriptionNamesThreeDimensionalShapeAndFormula() {
        val scene = WhiteboardScene()
        val args = JSONObject()
            .put("x", 30)
            .put("y", 40)
            .put("w", 220)
            .put("h", 140)
            .put("text", "体积\\n\$V=abc\$")
        WhiteboardTools.apply(scene, call("add_cuboid", args.toString()))

        val description = scene.sceneDescription()
        assertTrue(description.contains("3D长方体"))
        assertTrue(description.contains("公式=\"V=abc\""))
        assertTrue(description.contains("公式 LaTeX=\"V=abc\""))
    }

    @Test
    fun handlesIncrementPerType() {
        val scene = WhiteboardScene()
        WhiteboardTools.apply(scene, call("add_rectangle", """{"x":0,"y":0,"w":100,"h":100}"""))
        WhiteboardTools.apply(scene, call("add_rectangle", """{"x":0,"y":200,"w":100,"h":100}"""))
        val ids = scene.snapshot().filterIsInstance<ShapeElement>().map { it.id }
        assertEquals(2, ids.distinct().size)
    }

    @Test
    fun connectDrawsArrowBetweenNodeEdges() {
        val scene = WhiteboardScene()
        // 两个上下排列的矩形：上 (100..300, 100..200)，下 (100..300, 400..500)
        WhiteboardTools.apply(scene, call("add_rectangle", """{"x":100,"y":100,"w":200,"h":100}"""))
        WhiteboardTools.apply(scene, call("add_rectangle", """{"x":100,"y":400,"w":200,"h":100}"""))
        val out = WhiteboardTools.apply(scene, call("connect", """{"from":"rect_1","to":"rect_2"}"""))

        assertFalse(out.isError)
        val arrow = scene.snapshot().filterIsInstance<ShapeElement>().first { it.shape == "arrow" }
        // 起点吸附到上矩形底边 (y≈200)，终点吸附到下矩形顶边 (y≈400)，x 对齐两者中心 (200)
        assertEquals(200f, arrow.startX!!, 1f)
        assertEquals(200f, arrow.startY!!, 1f)
        assertEquals(200f, arrow.endX!!, 1f)
        assertEquals(400f, arrow.endY!!, 1f)
    }

    @Test
    fun connectWithUnknownHandleIsError() {
        val scene = WhiteboardScene()
        val out = WhiteboardTools.apply(scene, call("connect", """{"from":"rect_9","to":"rect_8"}"""))
        assertTrue(out.isError)
        assertTrue(scene.snapshot().isEmpty())
    }

    @Test
    fun arrowDashedFlagMapsToLineStyle() {
        val scene = WhiteboardScene()
        WhiteboardTools.apply(scene, call("add_arrow", """{"x1":0,"y1":0,"x2":100,"y2":0,"dashed":true}"""))
        val arrow = scene.snapshot().filterIsInstance<ShapeElement>().single()
        assertEquals("arrow", arrow.shape)
        assertEquals("dashed", arrow.lineStyle)
    }

    @Test
    fun shapesAndArrowsSupportEveryRealLineStyle() {
        val styles = listOf("solid", "dashed", "dotted", "wavy")
        styles.forEach { style ->
            val shapeScene = WhiteboardScene()
            WhiteboardTools.apply(
                shapeScene,
                call("add_ellipse", """{"x":10,"y":20,"w":180,"h":90,"line_style":"$style"}"""),
            )
            assertEquals(style, shapeScene.snapshot().filterIsInstance<ShapeElement>().single().lineStyle)

            val arrowScene = WhiteboardScene()
            WhiteboardTools.apply(
                arrowScene,
                call("add_arrow", """{"x1":0,"y1":0,"x2":100,"y2":50,"line_style":"$style"}"""),
            )
            assertEquals(style, arrowScene.snapshot().filterIsInstance<ShapeElement>().single().lineStyle)
        }
    }

    @Test
    fun explicitLineStyleWinsOverLegacyDashedFlagAndConnectSupportsWavy() {
        val arrowScene = WhiteboardScene()
        WhiteboardTools.apply(
            arrowScene,
            call("add_arrow", """{"x1":0,"y1":0,"x2":100,"y2":0,"dashed":true,"line_style":"dotted"}"""),
        )
        assertEquals("dotted", arrowScene.snapshot().filterIsInstance<ShapeElement>().single().lineStyle)

        val scene = WhiteboardScene()
        WhiteboardTools.apply(scene, call("add_rectangle", """{"x":0,"y":0,"w":100,"h":80}"""))
        WhiteboardTools.apply(scene, call("add_rectangle", """{"x":0,"y":200,"w":100,"h":80}"""))
        val out = WhiteboardTools.apply(
            scene,
            call("connect", """{"from":"rect_1","to":"rect_2","line_style":"wavy"}"""),
        )
        assertFalse(out.isError)
        val connection = scene.snapshot().filterIsInstance<ShapeElement>().first { it.shape == "arrow" }
        assertEquals("wavy", connection.lineStyle)
    }

    @Test
    fun addInkProducesColoredInkStrokeRelativeToFrame() {
        val scene = WhiteboardScene()
        val out = WhiteboardTools.apply(
            scene,
            call("add_ink", """{"points":[[100,100],[140,160],[200,120]],"color":"红","width":5}"""),
        )
        assertFalse(out.isError)
        val ink = scene.snapshot().filterIsInstance<InkElement>().single()
        assertTrue(ink.id.isNotBlank())
        assertEquals(0xFFE53935L, ink.color)
        assertEquals(5f, ink.strokeWidth)
        assertTrue(ink.aiGenerated)
        // 点相对 frame 原点存储：还原到绝对坐标应落在原始包围盒内
        val stroke = ink.strokes.single()
        assertEquals(3, stroke.size)
        val absFirstX = ink.frame.left + stroke.first().x
        val absFirstY = ink.frame.top + stroke.first().y
        assertEquals(100f, absFirstX, 0.5f)
        assertEquals(100f, absFirstY, 0.5f)
    }

    @Test
    fun addHighlighterProducesRealTransparentHighlighterInk() {
        val scene = WhiteboardScene()
        val out = WhiteboardTools.apply(
            scene,
            call(
                "add_highlighter",
                """{"points":[[30,40],[120,45],[210,42]],"color":"黄","width":20,"opacity":0.4}""",
            ),
        )

        assertFalse(out.isError)
        val ink = scene.snapshot().filterIsInstance<InkElement>().single()
        assertTrue(ink.id.isNotBlank())
        assertEquals(LEGACY_HIGHLIGHTER_BRUSH_ID, ink.brushId)
        assertEquals(20f, ink.strokeWidth)
        assertEquals(.4f, ink.opacity, .001f)
        assertEquals(0xFFFBC02DL, ink.color)
        assertTrue(ink.aiGenerated)
        assertTrue("add_highlighter" in WhiteboardTools.NAMES)
        assertTrue(WhiteboardTools.TOOLS.any { it.name == "add_highlighter" })
    }

    @Test
    fun addStickerResolvesChineseNameToExistingCatalogAsset() {
        val scene = WhiteboardScene()
        val out = WhiteboardTools.apply(
            scene,
            call("add_sticker", """{"x":70,"y":90,"sticker":"篮球","w":160,"h":150,"angle":12}"""),
        )

        assertFalse(out.isError)
        val sticker = scene.snapshot().filterIsInstance<StickerElement>().single()
        assertTrue(sticker.id.isNotBlank())
        assertEquals("sports_basketball", sticker.sticker)
        assertEquals(160f, sticker.frame.width)
        assertEquals(150f, sticker.frame.height)
        assertEquals(12f, sticker.rotation)
        assertTrue(scene.sceneDescription().contains("篮球"))
        assertTrue("add_sticker" in WhiteboardTools.NAMES)
        val definition = WhiteboardTools.TOOLS.single { it.name == "add_sticker" }
        assertFalse("贴纸 schema 不应内联整个素材目录", definition.parametersJson.contains("\"enum\""))
    }

    @Test
    fun ambiguousStickerRequestReturnsSuggestionsInsteadOfInventingAsset() {
        val scene = WhiteboardScene()
        val out = WhiteboardTools.apply(
            scene,
            call("add_sticker", """{"x":0,"y":0,"sticker":"球"}"""),
        )

        assertTrue(out.isError)
        assertTrue(out.content.contains("更具体"))
        assertTrue(scene.snapshot().isEmpty())
    }

    @Test
    fun stickyProtocolPersistsAllRenderedStylesAndReservesTextArea() {
        val styles = listOf("classic", "folder", "pin", "paperclip", "torn", "speech", "bookmark", "notebook")
        styles.forEach { style ->
            val scene = WhiteboardScene()
            val args = JSONObject()
                .put("x", 0)
                .put("y", 0)
                .put("w", 100)
                .put("h", 80)
                .put("style", style)
                .put("text", "这是一段需要自动换行并避开便签装饰区域的较长说明文字")
            val out = WhiteboardTools.apply(scene, call("add_sticky_note", args.toString()))

            assertFalse("$style 应执行成功", out.isError)
            val sticky = scene.snapshot().filterIsInstance<StickyNoteElement>().single()
            assertEquals(style, sticky.style)
            assertTrue("$style 应为换行文字增加高度", sticky.frame.height > 80f)
        }
        val schema = WhiteboardTools.TOOLS.single { it.name == "add_sticky_note" }.parametersJson
        styles.forEach { assertTrue("schema 应开放 $it", schema.contains("\"$it\"")) }
    }

    @Test
    fun addInkRejectsTooFewPoints() {
        val scene = WhiteboardScene()
        val out = WhiteboardTools.apply(scene, call("add_ink", """{"points":[[10,10]]}"""))
        assertTrue(out.isError)
        assertTrue(scene.snapshot().isEmpty())
    }

    @Test
    fun clearBoardEmptiesScene() {
        val scene = WhiteboardScene()
        WhiteboardTools.apply(scene, call("add_rectangle", """{"x":0,"y":0,"w":10,"h":10}"""))
        assertFalse(scene.snapshot().isEmpty())
        val first = WhiteboardTools.apply(scene, call("clear_board", "{}"))
        assertTrue(first.isError)
        assertFalse(scene.snapshot().isEmpty())
        WhiteboardTools.apply(scene, call("clear_board", "{}"))
        assertTrue(scene.snapshot().isEmpty())
    }

    @Test
    fun parseColorHandlesHexAndNames() {
        assertEquals(0xFF1E88E5L, WhiteboardTools.parseColor("蓝", 0x0L))
        assertEquals(0xFF1E88E5L, WhiteboardTools.parseColor("blue", 0x0L))
        assertEquals(0xFFFF0000L, WhiteboardTools.parseColor("#FF0000", 0x0L))
        assertEquals(0xFF112233L, WhiteboardTools.parseColor("#123", 0x0L))
        assertEquals(WhiteboardTools.DEFAULT_STROKE, WhiteboardTools.parseColor("", WhiteboardTools.DEFAULT_STROKE))
        assertEquals(WhiteboardTools.DEFAULT_STROKE, WhiteboardTools.parseColor("不是颜色", WhiteboardTools.DEFAULT_STROKE))
    }
}
