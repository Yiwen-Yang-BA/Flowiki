package com.feng.suixinji.ai

import com.feng.suixinji.ui.editor.CanvasElement
import com.feng.suixinji.ui.editor.DEFAULT_PAGE_HEIGHT
import com.feng.suixinji.ui.editor.DEFAULT_PAGE_WIDTH
import com.feng.suixinji.ui.editor.FormulaElement
import com.feng.suixinji.ui.editor.InkElement
import com.feng.suixinji.ui.editor.LEGACY_HIGHLIGHTER_BRUSH_ID
import com.feng.suixinji.ui.editor.RichStyle
import com.feng.suixinji.ui.editor.ShapeElement
import com.feng.suixinji.ui.editor.StickerAsset
import com.feng.suixinji.ui.editor.StickerCatalog
import com.feng.suixinji.ui.editor.StickerElement
import com.feng.suixinji.ui.editor.StickyNoteElement
import com.feng.suixinji.ui.editor.TextElement
import com.feng.suixinji.ui.editor.UFrame
import com.feng.suixinji.ui.editor.UPoint
import com.feng.suixinji.ui.editor.uid
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import org.json.JSONObject

/**
 * 随心记白板工具命名空间 —— 端上"类 Excalidraw MCP"协议。
 *
 * 本项目不需要真正的网络 MCP server：一组本地 function-calling 工具就是等价的"MCP 服务端"。
 * 模型像调用 search_image 一样自主决定何时画图，每次调用在 [WhiteboardScene] 上放一个形状/文字/
 * 连线，产出真正的 [CanvasElement]，因此既能在 Studio 内联预览，也能直接落到笔记白板。
 *
 * 坐标系与笔记页一致：页面默认 1000 × 1400（左上角为原点，y 向下）。每个 create 类工具返回一个
 * 短句柄（rect_1 / node_2 …），供 [connect] 后续按句柄连线——与 excalidraw-mcp 的用法一致。
 *
 * [apply] 是纯逻辑（不依赖 Android），便于 JVM 单测。
 */
object WhiteboardTools {

    /** 工具名集合，供 agent loop 判断某个工具调用是否属于白板命名空间。 */
    val NAMES: Set<String> = setOf(
        "add_rectangle", "add_ellipse", "add_diamond",
        "add_cuboid", "add_sphere", "add_cylinder", "add_cone",
        "add_text", "add_sticky_note", "add_sticker", "add_arrow", "add_ink", "add_highlighter",
        "add_formula", "draw_flowchart", "connect", "clear_board",
    )

    private val stickerAssets: List<StickerAsset> = StickerCatalog.categories.flatMap { it.assets }
    private val stickyStyles = setOf(
        "classic", "folder", "pin", "paperclip", "torn", "speech", "bookmark", "notebook",
    )
    private val lineStyles = setOf("solid", "dashed", "dotted", "wavy")

    /** 交给模型的工具定义（OpenAI/Anthropic 双协议通用）。 */
    val TOOLS: List<AiToolDefinition> = listOf(
        boxTool(
            "add_rectangle",
            "在白板上画一个矩形（可作为流程/结构图的节点）。返回该矩形的句柄 id，可用于之后 connect 连线。",
        ),
        boxTool(
            "add_ellipse",
            "在白板上画一个椭圆/圆（常用作起止节点）。返回句柄 id。",
        ),
        boxTool(
            "add_diamond",
            "在白板上画一个菱形（常用作判断/分支节点）。返回句柄 id。",
        ),
        boxTool(
            "add_cuboid",
            "在白板上画一个三维长方体/立方体。适合解释空间结构、体积、张量、数据块或分层容器。" +
                "3D 图形只使用 stroke_color 线色，fill_color 会被忽略。返回句柄 id。",
        ),
        boxTool(
            "add_sphere",
            "在白板上画一个三维球体。适合解释球面、轨道、全局范围、原子或三维空间中的点集。" +
                "3D 图形只使用 stroke_color 线色，fill_color 会被忽略。返回句柄 id。",
        ),
        boxTool(
            "add_cylinder",
            "在白板上画一个三维圆柱体。适合解释容器、管道、数据库、体积或圆柱坐标。" +
                "3D 图形只使用 stroke_color 线色，fill_color 会被忽略。返回句柄 id。",
        ),
        boxTool(
            "add_cone",
            "在白板上画一个三维圆锥体。适合解释视锥、光锥、层级收敛、圆锥曲线或方向范围。" +
                "3D 图形只使用 stroke_color 线色，fill_color 会被忽略。返回句柄 id。",
        ),
        AiToolDefinition(
            name = "add_text",
            description = "在白板指定位置写一段文字标签（不带边框）。可用 \\n 换行；内容中的 " +
                "\$...\$、\$\$...\$\$、\\(...\\)、\\[...\\] 会自动转成原生公式元素，因此文字和公式可以混排。" +
                "纯 LaTeX 也会自动分流为公式；仍可用 add_formula 显式添加公式。",
            parametersJson = """
                {"type":"object","properties":{
                "x":{"type":"number","description":"左上角 x（0-1000）"},
                "y":{"type":"number","description":"左上角 y（0-1400）"},
                "text":{"type":"string","description":"文字内容，可含 \\n 换行"},
                "size":{"type":"number","description":"字号，默认 20"},
                "color":{"type":"string","description":"文字颜色，#RRGGBB 或颜色名，默认深灰"},
                "max_width":{"type":"number","description":"超过该宽度自动换行，可选"},
                "angle":{"type":"number","description":"顺时针倾斜角度（度），默认 0"}
                },"required":["x","y","text"]}
            """.trimIndent(),
        ),
        AiToolDefinition(
            name = "add_sticky_note",
            description = "在白板上贴一张便签（带底色的卡片，适合放要点/提示）。返回句柄 id。",
            parametersJson = """
                {"type":"object","properties":{
                "x":{"type":"number"},"y":{"type":"number"},
                "text":{"type":"string","description":"便签文字"},
                "w":{"type":"number","description":"宽，默认 200"},
                "h":{"type":"number","description":"高，默认 140"},
                "color":{"type":"string","description":"便签底色，默认淡黄"},
                "style":{"type":"string","enum":["classic","folder","pin","paperclip","torn","speech","bookmark","notebook"],
                "description":"便签真实样式：classic 经典、folder 文件夹、pin 大头钉、paperclip 回形针、torn 撕边纸、speech 对话气泡、bookmark 书签卡、notebook 线圈便签；默认 classic"}
                },"required":["x","y","text"]}
            """.trimIndent(),
        ),
        stickerTool(),
        AiToolDefinition(
            name = "add_arrow",
            description = "按坐标画一条带箭头的连线（from → to）。若要连接两个已画出的节点，优先用 connect。" +
                "多条箭头要共用同一个起点时，给它们相同的 (x1,y1) 即可。",
            parametersJson = """
                {"type":"object","properties":{
                "x1":{"type":"number"},"y1":{"type":"number"},
                "x2":{"type":"number"},"y2":{"type":"number"},
                "label":{"type":"string","description":"线上标签，可选"},
                "line_style":{"type":"string","enum":["solid","dashed","dotted","wavy"],
                "description":"线型：实线、虚线、点线或波浪线；默认 solid"},
                "dashed":{"type":"boolean","description":"旧版兼容字段；true 等价于 line_style=dashed"},
                "color":{"type":"string","description":"颜色，默认深灰"}
                },"required":["x1","y1","x2","y2"]}
            """.trimIndent(),
        ),
        AiToolDefinition(
            name = "add_highlighter",
            description = "用真实荧光笔在白板上标记一条半透明自由笔迹。适合高亮句子、圈出重点或标注区域；" +
                "使用一串较密的点得到平滑轨迹。与 add_ink 不同，它会保存为荧光笔 brushId 并保留透明度。",
            parametersJson = """
                {"type":"object","properties":{
                "points":{"type":"array","items":{"type":"array","items":{"type":"number"}},
                "description":"点序列，每个点是 [x,y]（页面坐标 0-1000 / 0-1400），至少 2 个点"},
                "color":{"type":"string","description":"荧光色，#RRGGBB 或颜色名，默认黄色"},
                "width":{"type":"number","description":"荧光笔宽度，默认 18"},
                "opacity":{"type":"number","minimum":0.1,"maximum":0.7,"description":"透明度，默认 0.35"},
                "closed":{"type":"boolean","description":"是否首尾相连，默认否"}
                },"required":["points"]}
            """.trimIndent(),
        ),
        AiToolDefinition(
            name = "add_ink",
            description = "用画笔手绘一条自由笔迹（折线或曲线，由一串点连成）。适合下划线、圈重点、勾画箭头、" +
                "手绘示意曲线等。可自定义笔迹颜色与粗细——想强调就换颜色。曲线请给密一点的点让线条平滑。",
            parametersJson = """
                {"type":"object","properties":{
                "points":{"type":"array","items":{"type":"array","items":{"type":"number"}},
                "description":"点序列，每个点是 [x,y]（页面坐标 0-1000 / 0-1400），至少 2 个点"},
                "color":{"type":"string","description":"笔迹颜色，#RRGGBB 或颜色名，默认深灰"},
                "width":{"type":"number","description":"笔迹粗细，默认 3"},
                "closed":{"type":"boolean","description":"是否首尾相连成闭合形状，默认否"}
                },"required":["points"]}
            """.trimIndent(),
        ),
        AiToolDefinition(
            name = "add_formula",
            description = "在白板上渲染一条排版精美的公式（LaTeX）。支持数学（\\frac 分式、上下标、\\sqrt 根式、" +
                "\\sum/\\int 大型算符、矩阵/方程组环境）、物理符号（\\hbar、\\vec 等）与化学（mhchem 风格 \\ce{...}：" +
                "自动下标、电荷、<=> 可逆箭头、->[条件] 反应条件、CH3-CH2-OH 单/双/三键）。" +
                "有机键线式结构用 \\chemfig{...}：键 - = ~，方向 [:角度]，支链 (...)，环 *n(...)，" +
                "如苯环 \\chemfig{*6(=-=-=)}、苯酚 \\chemfig{*6(=-=(-OH)-=)}、异丙醇 \\chemfig{CH_3-CH(-[:90]OH)-CH_3}。" +
                "讲解公式或结构式时优先用它而不是 add_text。",
            parametersJson = """
                {"type":"object","properties":{
                "x":{"type":"number","description":"左上角 x（0-1000）"},
                "y":{"type":"number","description":"左上角 y（0-1400）"},
                "latex":{"type":"string","description":"LaTeX 源码，如 \\frac{a}{b} 或 \\ce{2H2 + O2 -> 2H2O}"},
                "size":{"type":"number","description":"基准字号，默认 26"},
                "color":{"type":"string","description":"颜色，#RRGGBB 或颜色名，默认深灰"}
                },"required":["x","y","latex"]}
            """.trimIndent(),
        ),
        AiToolDefinition(
            name = "draw_flowchart",
            description = "一次画出整张流程/结构/关系图：传入节点数组和连线数组，自动完成节点尺寸计算、分层布局、" +
                "居中对齐与防重叠，并按边自动连好箭头。画多节点图时必须优先用它，而不是逐个 add_rectangle + connect。" +
                "返回每个节点的句柄，之后仍可用 connect 补充连线或用其他工具在旁边标注。",
            parametersJson = """
                {"type":"object","properties":{
                "direction":{"type":"string","enum":["down","right"],"description":"主流向：down 从上往下（默认），right 从左往右"},
                "nodes":{"type":"array","description":"节点列表（按逻辑顺序）","items":{"type":"object","properties":{
                  "id":{"type":"string","description":"节点标识，供 edges 引用，如 start / step1"},
                  "text":{"type":"string","description":"节点内文字"},
                  "shape":{"type":"string","enum":["rectangle","ellipse","diamond"],"description":"默认 rectangle；起止用 ellipse，判断用 diamond"},
                  "color":{"type":"string","description":"描边色，#RRGGBB 或色名"},
                  "fill":{"type":"string","description":"填充色，可选"}
                },"required":["id","text"]}},
                "edges":{"type":"array","description":"连线列表","items":{"type":"object","properties":{
                  "from":{"type":"string"},"to":{"type":"string"},
                  "label":{"type":"string","description":"线上标签，如 是/否"},
                  "dashed":{"type":"boolean"},"color":{"type":"string"}
                },"required":["from","to"]}},
                "y":{"type":"number","description":"图整体顶部 y；不传则自动放在已有内容下方"}
                },"required":["nodes"]}
            """.trimIndent(),
        ),
        AiToolDefinition(
            name = "connect",
            description = "用带箭头的连线连接两个已存在的节点（按句柄 id），箭头自动吸附到节点边缘。",
            parametersJson = """
                {"type":"object","properties":{
                "from":{"type":"string","description":"起点节点句柄 id，如 rect_1"},
                "to":{"type":"string","description":"终点节点句柄 id"},
                "label":{"type":"string","description":"线上标签，可选"},
                "line_style":{"type":"string","enum":["solid","dashed","dotted","wavy"],
                "description":"线型：实线、虚线、点线或波浪线；默认 solid"},
                "dashed":{"type":"boolean","description":"旧版兼容字段；true 等价于 line_style=dashed"},
                "color":{"type":"string"}
                },"required":["from","to"]}
            """.trimIndent(),
        ),
        AiToolDefinition(
            name = "clear_board",
            description = "清空当前白板上所有已画的内容，重新开始。",
            parametersJson = """{"type":"object","properties":{}}""",
        ),
    )

    private fun boxTool(name: String, description: String) = AiToolDefinition(
        name = name,
        description = "$description 节点内文字会自动换行，节点会自动加大以容纳文字，所以 w/h 给期望的最小尺寸即可。",
        parametersJson = """
            {"type":"object","properties":{
            "x":{"type":"number","description":"左上角 x（0-1000）"},
            "y":{"type":"number","description":"左上角 y（0-1400）"},
            "w":{"type":"number","description":"期望最小宽度（文字放不下时会自动加宽）"},
            "h":{"type":"number","description":"期望最小高度（文字放不下时会自动加高）"},
            "text":{"type":"string","description":"节点内文字标签，会自动换行居中，可选；可用 $...$ 混排 LaTeX 公式"},
            "stroke_color":{"type":"string","description":"描边与文字颜色，#RRGGBB 或颜色名"},
            "fill_color":{"type":"string","description":"2D 图形填充色，可选；3D 图形会忽略此字段并保持透明"},
            "line_style":{"type":"string","enum":["solid","dashed","dotted","wavy"],
            "description":"轮廓线型：实线、虚线、点线或波浪线；默认 solid"},
            "angle":{"type":"number","description":"顺时针倾斜角度（度），默认 0"}
            },"required":["x","y","w","h"]}
        """.trimIndent(),
    )

    private fun stickerTool(): AiToolDefinition {
        val categorySummary = StickerCatalog.categories.joinToString("、") { category ->
            "${category.label}(${category.id})"
        }
        return AiToolDefinition(
            name = "add_sticker",
            description = "把应用内置的真实贴纸素材放到白板上，不生成占位图。支持的类别：$categorySummary。" +
                "sticker 可传素材 id，也兼容素材的中文名称；返回贴纸句柄 id。",
            parametersJson = """
                {"type":"object","properties":{
                "x":{"type":"number","description":"左上角 x（0-1000）"},
                "y":{"type":"number","description":"左上角 y（0-1400）"},
                "sticker":{"type":"string","description":"想要的贴纸中文名或 StickerCatalog 素材 id，例如 篮球、挥手小猫、sports_basketball"},
                "w":{"type":"number","description":"显示宽度，默认 140"},
                "h":{"type":"number","description":"显示高度，默认 140"},
                "angle":{"type":"number","description":"顺时针旋转角度（度），默认 0"}
                },"required":["x","y","sticker"]}
            """.trimIndent(),
        )
    }

    /**
     * 应用一次白板工具调用：解析参数、构造元素并追加到 [scene]，返回给模型的结果文本。
     * 未知工具名不会走到这里（由调用方按 [NAMES] 过滤）。
     */
    fun apply(scene: WhiteboardScene, call: AiToolCall): AiToolOutput = runCatching {
        val args = JSONObject(call.argumentsJson.ifBlank { "{}" })
        when (call.name) {
            "add_rectangle" -> scene.addBox("rectangle", "rect", args)
            "add_ellipse" -> scene.addBox("ellipse", "ellipse", args)
            "add_diamond" -> scene.addBox("diamond", "diamond", args)
            "add_cuboid" -> scene.addBox("cuboid", "cuboid", args, dimension = "3d")
            "add_sphere" -> scene.addBox("sphere", "sphere", args, dimension = "3d")
            "add_cylinder" -> scene.addBox("cylinder", "cylinder", args, dimension = "3d")
            "add_cone" -> scene.addBox("cone", "cone", args, dimension = "3d")
            "add_text" -> scene.addText(args)
            "add_sticky_note" -> scene.addSticky(args)
            "add_sticker" -> scene.addSticker(args)
            "add_arrow" -> scene.addArrow(args)
            "add_ink" -> scene.addInk(args)
            "add_highlighter" -> scene.addHighlighter(args)
            "add_formula" -> scene.addFormula(args)
            "draw_flowchart" -> scene.drawFlowchart(args)
            "connect" -> scene.connect(args)
            "clear_board" -> scene.clear()
            else -> AiToolOutput("未知白板工具：${call.name}", isError = true)
        }
    }.getOrElse { error ->
        AiToolOutput("白板工具 ${call.name} 执行失败：${error.message ?: "参数错误"}", isError = true)
    }

    // ---------------------------------------------------------------------------------------
    // 颜色解析：接收 #RRGGBB / #AARRGGBB / 常见中英文色名，输出 0xAARRGGBB 的 Long
    // ---------------------------------------------------------------------------------------

    internal fun parseColor(raw: String?, default: Long): Long {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty()) return default
        NAMED_COLORS[value.lowercase()]?.let { return it }
        if (value.startsWith("#")) {
            val hex = value.substring(1)
            runCatching {
                return when (hex.length) {
                    6 -> 0xFF000000L or hex.toLong(16)
                    8 -> hex.toLong(16)
                    3 -> {
                        val r = hex[0]; val g = hex[1]; val b = hex[2]
                        0xFF000000L or "$r$r$g$g$b$b".toLong(16)
                    }
                    else -> default
                }
            }
        }
        return default
    }

    /** 支持模型按稳定资源 id 选贴纸，也兼容直接给出菜单中的中文素材名。 */
    internal fun resolveStickerAsset(raw: String?): StickerAsset? {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty()) return null
        stickerAssets.firstOrNull { asset ->
            asset.id.equals(value, ignoreCase = true) || asset.contentDescription == value
        }?.let { return it }

        // 只在包含匹配得到唯一结果时自动采用，避免“球”之类宽泛请求被静默选成错误贴纸。
        val normalized = value.lowercase().replace(' ', '_').replace('-', '_')
        return stickerAssets.filter { asset ->
            asset.id.lowercase().contains(normalized) || asset.contentDescription.contains(value)
        }.singleOrNull()
    }

    internal fun stickerSuggestions(raw: String?, limit: Int = 8): List<StickerAsset> {
        val value = raw?.trim().orEmpty()
        val normalized = value.lowercase().replace(' ', '_').replace('-', '_')
        val matches = if (value.isBlank()) emptyList() else stickerAssets.filter { asset ->
            asset.id.lowercase().contains(normalized) || asset.contentDescription.contains(value) ||
                value.contains(asset.contentDescription)
        }
        return (matches.ifEmpty { stickerAssets }).take(limit)
    }

    internal fun stickerLabelOf(id: String): String? =
        stickerAssets.firstOrNull { it.id == id }?.contentDescription

    internal fun parseStickyStyle(raw: String?): String {
        val value = raw?.trim()?.lowercase().orEmpty().ifBlank { "classic" }
        require(value in stickyStyles) {
            "style 只支持 ${stickyStyles.joinToString("/")}"
        }
        return value
    }

    /**
     * 统一线型解析。显式 line_style 优先；未提供时继续接受旧版 dashed=true。
     * 中文别名只用于容错，交给模型的 schema 始终使用稳定英文 id。
     */
    internal fun parseLineStyle(args: JSONObject): String {
        val raw = args.optString("line_style").trim().lowercase()
        if (raw.isBlank()) return if (args.optBoolean("dashed", false)) "dashed" else "solid"
        val value = when (raw) {
            "实线" -> "solid"
            "虚线" -> "dashed"
            "点线", "点状线" -> "dotted"
            "波浪线" -> "wavy"
            else -> raw
        }
        require(value in lineStyles) {
            "line_style 只支持 ${lineStyles.joinToString("/")}"
        }
        return value
    }

    private val NAMED_COLORS: Map<String, Long> = mapOf(
        "黑" to 0xFF202124L, "black" to 0xFF202124L,
        "白" to 0xFFFFFFFFL, "white" to 0xFFFFFFFFL,
        "红" to 0xFFE53935L, "red" to 0xFFE53935L,
        "蓝" to 0xFF1E88E5L, "blue" to 0xFF1E88E5L,
        "绿" to 0xFF43A047L, "green" to 0xFF43A047L,
        "黄" to 0xFFFBC02DL, "yellow" to 0xFFFBC02DL,
        "橙" to 0xFFFB8C00L, "orange" to 0xFFFB8C00L,
        "紫" to 0xFF8E24AAL, "purple" to 0xFF8E24AAL,
        "灰" to 0xFF9E9E9EL, "gray" to 0xFF9E9E9EL, "grey" to 0xFF9E9E9EL,
        "粉" to 0xFFEC407AL, "pink" to 0xFFEC407AL,
        "青" to 0xFF00ACC1L, "cyan" to 0xFF00ACC1L,
    )

    /** 反向映射：ARGB 颜色值 → 中文色名（用于给模型描述它用了什么颜色）。 */
    private val COLOR_NAMES: Map<Long, String> = buildMap {
        NAMED_COLORS.forEach { (name, argb) ->
            // 中文键优先，英文键只在没中文时补
            if (name.first() in '\u4e00'..'\u9fff') put(argb, name)
            else if (!containsKey(argb)) put(argb, name)
        }
    }

    /** 返回 ARGB 颜色值对应的中文色名（如"红"/"蓝"），未命名返回 null。 */
    internal fun colorNameOf(argb: Long): String? = COLOR_NAMES[argb]

    /**
     * 计算一个颜色的"超深色"版本：把 RGB 各通道乘以 0.55，保持 alpha。
     * 用于形状内文字颜色——文字用形状描边色或填充色的超深版本，保证可读对比度。
     */
    internal fun darkerColorOf(argb: Long): Long {
        val a = (argb ushr 24) and 0xFF
        val r = ((argb ushr 16) and 0xFF) * 55 / 100
        val g = ((argb ushr 8) and 0xFF) * 55 / 100
        val b = (argb and 0xFF) * 55 / 100
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }

    internal const val DEFAULT_STROKE = 0xFF1E88E5L
    internal const val DEFAULT_HIGHLIGHT_COLOR = 0xFFFFEB3BL
}

/** 白板标签的轻量富文本模型。公式保持 LaTeX，普通文字保持原文。 */
private data class RichLabelToken(
    val content: String,
    val formula: Boolean,
)

private data class RichLabelLine(
    val tokens: List<RichLabelToken>,
)

private data class MeasuredLabelToken(
    val source: RichLabelToken,
    val width: Float,
    val height: Float,
)

private data class MeasuredLabelLine(
    val tokens: List<MeasuredLabelToken>,
    val width: Float,
    val height: Float,
)

private data class MeasuredRichLabel(
    val lines: List<MeasuredLabelLine>,
    val width: Float,
    val height: Float,
    val lineGap: Float,
) {
    val hasFormula: Boolean get() = lines.any { line -> line.tokens.any { it.source.formula } }
    val hasPlainText: Boolean get() = lines.any { line -> line.tokens.any { !it.source.formula } }
}

/**
 * 可变白板场景累加器。持有已画元素与"语义句柄 → 元素"映射（供 connect 引用）。
 * 每个方法追加/修改元素后由调用方取 [snapshot] 增量上屏。非线程安全：由单个 agent loop 串行调用。
 */
class WhiteboardScene(
    val pageId: String = uid(),
    val pageWidth: Float = DEFAULT_PAGE_WIDTH,
    val pageHeight: Float = DEFAULT_PAGE_HEIGHT,
) {
    private val elements = mutableListOf<CanvasElement>()
    private val handles = LinkedHashMap<String, ShapeElement>()
    private val counters = HashMap<String, Int>()
    private var zTop = 0
    /** clear_board 二次确认：第一次拒绝并设置标志，第二次强制执行。避免模型误调导致画布消失。 */
    private var clearPending = false

    /** 当前场景的不可变快照，可安全交给 Compose 状态。 */
    fun snapshot(): List<CanvasElement> = elements.toList()

    /**
     * 给模型的画布全貌描述：列出每个元素是什么、在哪里、多大、有什么文字/颜色。
     * 让模型在写最终正文解释时能准确对应自己画的内容，避免"图与解释对不上"。
     */
    fun sceneDescription(): String {
        if (elements.isEmpty()) return "（画布为空）"
        val sb = StringBuilder("画布上已绘制 ${elements.size} 个元素：\n")
        elements.sortedBy { it.zIndex }.forEach { el ->
            sb.append("- ")
            when (el) {
                is ShapeElement -> {
                    val shapeName = when (el.shape) {
                        "rectangle" -> "矩形"
                        "ellipse" -> "椭圆"
                        "diamond" -> "菱形"
                        "cuboid" -> "长方体"
                        "sphere" -> "球体"
                        "cylinder" -> "圆柱体"
                        "cone" -> "圆锥体"
                        "line" -> "直线"
                        "arrow" -> "箭头"
                        else -> el.shape
                    }
                    if (el.dimension == "3d") sb.append("3D")
                    sb.append(shapeName)
                    // ShapeElement 本身不存文字，文字是同位置的 TextElement；这里查一下作为标签显示。
                    val label = elements.filterIsInstance<TextElement>()
                        .firstOrNull { t ->
                            t.frame.left >= el.frame.left - 2f &&
                                t.frame.top >= el.frame.top - 2f &&
                                t.frame.left + t.frame.width <= el.frame.left + el.frame.width + 2f &&
                                t.frame.top + t.frame.height <= el.frame.top + el.frame.height + 2f
                        }
                    label?.text?.takeIf { it.isNotBlank() }?.let { sb.append(" 文字=\"$it\"") }
                    val formulaLabel = elements.filterIsInstance<FormulaElement>()
                        .firstOrNull { formula ->
                            formula.frame.left >= el.frame.left - 2f &&
                                formula.frame.top >= el.frame.top - 2f &&
                                formula.frame.right <= el.frame.right + 2f &&
                                formula.frame.bottom <= el.frame.bottom + 2f
                        }
                    formulaLabel?.latex?.takeIf { it.isNotBlank() }?.let { sb.append(" 公式=\"$it\"") }
                    sb.append(" 位置=(${el.frame.left.toInt()},${el.frame.top.toInt()}) 尺寸=(${el.frame.width.toInt()}×${el.frame.height.toInt()})")
                    val colorName = WhiteboardTools.colorNameOf(el.strokeColor)
                    if (colorName != null) sb.append(" 颜色=$colorName")
                }
                is TextElement -> {
                    sb.append("文字 \"${el.text}\" 位置=(${el.frame.left.toInt()},${el.frame.top.toInt()})")
                }
                is FormulaElement -> {
                    sb.append(
                        "公式 LaTeX=\"${el.latex}\" 位置=(${el.frame.left.toInt()},${el.frame.top.toInt()}) " +
                            "尺寸=(${el.frame.width.toInt()}×${el.frame.height.toInt()})",
                    )
                }
                is StickyNoteElement -> {
                    sb.append("便签(style=${el.style}) \"${el.text}\" 位置=(${el.frame.left.toInt()},${el.frame.top.toInt()}) 尺寸=(${el.frame.width.toInt()}×${el.frame.height.toInt()})")
                }
                is StickerElement -> {
                    val label = WhiteboardTools.stickerLabelOf(el.sticker) ?: el.sticker
                    sb.append("贴纸 \"$label\"(id=${el.sticker}) 位置=(${el.frame.left.toInt()},${el.frame.top.toInt()}) 尺寸=(${el.frame.width.toInt()}×${el.frame.height.toInt()})")
                }
                is InkElement -> {
                    val highlighter = el.brushId == LEGACY_HIGHLIGHTER_BRUSH_ID
                    val kind = if (highlighter) "荧光笔标记" else "手绘笔迹"
                    sb.append("$kind(${el.strokes.sumOf { it.size }}个点)")
                    if (highlighter) sb.append(" 透明度=${"%.2f".format(el.opacity)}")
                    sb.append(" 位置=(${el.frame.left.toInt()},${el.frame.top.toInt()})")
                }
                else -> sb.append(el::class.simpleName ?: "元素")
            }
            sb.append("\n")
        }
        return sb.toString().trimEnd()
    }

    private fun nextHandle(prefix: String): String {
        val n = (counters[prefix] ?: 0) + 1
        counters[prefix] = n
        return "${prefix}_$n"
    }

    /**
     * 预设复合工具：一次画出整张流程/结构图。
     * 节点尺寸按文字自动计算、按 rank 分层布局、行内居中、固定间距，从源头避免
     * "逐个摆节点 → 重叠 → 重试" 的多轮浪费；连线复用 connect 的边缘吸附。
     */
    internal fun drawFlowchart(args: JSONObject): AiToolOutput {
        val nodesJson = args.optJSONArray("nodes")
            ?: return AiToolOutput("draw_flowchart 缺少 nodes 参数", isError = true)
        data class FlowNode(
            val id: String, val text: String, val shape: String,
            val stroke: Long, val fill: Long?, var w: Float = 0f, var h: Float = 0f,
        )
        val nodes = buildList {
            for (i in 0 until nodesJson.length()) {
                val n = nodesJson.optJSONObject(i) ?: continue
                val id = n.optString("id").trim()
                val text = normalizeEscapedLineBreaks(n.optString("text")).trim()
                if (id.isEmpty() || text.isEmpty()) continue
                add(FlowNode(
                    id = id,
                    text = text,
                    shape = n.optString("shape").ifBlank { "rectangle" },
                    stroke = WhiteboardTools.parseColor(n.optString("color").ifBlank { null }, WhiteboardTools.DEFAULT_STROKE),
                    fill = n.optString("fill").ifBlank { null }?.let { WhiteboardTools.parseColor(it, 0x00FFFFFFL) },
                ))
            }
        }
        require(nodes.isNotEmpty()) { "nodes 里没有有效节点（每个节点需要 id 和 text）" }
        require(nodes.map { it.id }.toSet().size == nodes.size) { "节点 id 重复" }

        data class FlowEdge(val from: String, val to: String, val label: String?, val dashed: Boolean, val color: String?)
        val edgesJson = args.optJSONArray("edges")
        val edges = buildList {
            if (edgesJson != null) for (i in 0 until edgesJson.length()) {
                val e = edgesJson.optJSONObject(i) ?: continue
                val from = e.optString("from").trim(); val to = e.optString("to").trim()
                if (from.isEmpty() || to.isEmpty()) continue
                add(FlowEdge(from, to, e.optString("label").ifBlank { null }, e.optBoolean("dashed", false),
                    e.optString("color").ifBlank { null }))
            }
        }

        // 节点尺寸：与 addBox 相同的文字度量口径，保证 addBox 不再二次放大
        nodes.forEach { node ->
            val lines = wrapText(node.text, 180f, LABEL_SIZE)
            val longest = lines.maxOf { lineWidth(it, LABEL_SIZE) }
            val (factorW, factorH) = shapeLabelFactor(node.shape)
            node.w = max(140f, (longest + 40f) * factorW)
            node.h = max(72f, (lines.size * LABEL_SIZE * 1.36f + 32f) * factorH)
        }

        // 分层：沿边松弛出 rank（rank[to] ≥ rank[from]+1），迭代次数封顶以容忍环
        val rank = LinkedHashMap<String, Int>()
        nodes.forEach { rank[it.id] = 0 }
        var pass = 0
        while (pass++ < nodes.size) {
            var changed = false
            edges.forEach { edge ->
                val from = rank[edge.from] ?: return@forEach
                val to = rank[edge.to] ?: return@forEach
                if (from + 1 > to && from + 1 < nodes.size) { rank[edge.to] = from + 1; changed = true }
            }
            if (!changed) break
        }
        val ranks = nodes.groupBy { rank[it.id] ?: 0 }.toSortedMap()

        // 布局：down 逐行往下、行内水平居中；right 逐列往右、列内垂直居中
        val down = args.optString("direction").ifBlank { "down" } != "right"
        val mainGap = 90f
        val crossGap = 60f
        val laneSizes = ranks.mapValues { (_, laneNodes) ->
            if (down) laneNodes.maxOf { it.h } else laneNodes.maxOf { it.w }
        }
        val laneSpans = ranks.mapValues { (_, laneNodes) ->
            val total = laneNodes.sumOf { (if (down) it.w else it.h).toDouble() }.toFloat()
            total + crossGap * (laneNodes.size - 1)
        }
        val maxSpan = laneSpans.values.max()
        val originCross = if (down) ((pageWidth - maxSpan) / 2f).coerceAtLeast(30f) else {
            args.optDouble("y", -1.0).toFloat().takeIf { it >= 0 } ?: ((overallBounds()?.bottom ?: 60f) + 60f)
        }
        val originMain = if (down) {
            args.optDouble("y", -1.0).toFloat().takeIf { it >= 0 } ?: ((overallBounds()?.bottom ?: 60f) + 60f)
        } else 40f

        val nodePos = HashMap<String, Pair<Float, Float>>()
        var mainCursor = originMain
        ranks.forEach { (r, laneNodes) ->
            val laneSize = laneSizes[r] ?: 0f
            var crossCursor = originCross + (maxSpan - (laneSpans[r] ?: 0f)) / 2f
            laneNodes.forEach { node ->
                if (down) {
                    nodePos[node.id] = crossCursor to (mainCursor + (laneSize - node.h) / 2f)
                    crossCursor += node.w + crossGap
                } else {
                    nodePos[node.id] = (mainCursor + (laneSize - node.w) / 2f) to crossCursor
                    crossCursor += node.h + crossGap
                }
            }
            mainCursor += laneSize + mainGap
        }

        // 落节点：走 addBox（含富标签/公式渲染），并把节点 id 注册为句柄别名供后续 connect
        val handleNames = mutableListOf<String>()
        nodes.forEach { node ->
            val (x, y) = nodePos[node.id] ?: (0f to 0f)
            val boxArgs = JSONObject()
                .put("x", x.toDouble()).put("y", y.toDouble())
                .put("w", node.w.toDouble()).put("h", node.h.toDouble())
                .put("text", node.text)
            if (node.stroke != WhiteboardTools.DEFAULT_STROKE) boxArgs.put("stroke_color", String.format("#%06X", node.stroke and 0xFFFFFF))
            node.fill?.let { boxArgs.put("fill_color", String.format("#%06X", it and 0xFFFFFF)) }
            addBox(node.shape, "node", boxArgs)
            handles.entries.lastOrNull()?.let { entry ->
                if (node.id !in handles) handles[node.id] = entry.value
                handleNames += "${node.id}=${entry.key}"
            }
        }

        // 连线：复用 connect（箭头吸附边缘 + 中点标签）
        var connected = 0
        val missing = mutableListOf<String>()
        edges.forEach { edge ->
            if (edge.from !in handles || edge.to !in handles) {
                missing += "${edge.from}->${edge.to}"
                return@forEach
            }
            val connectArgs = JSONObject().put("from", edge.from).put("to", edge.to)
            edge.label?.let { connectArgs.put("label", it) }
            if (edge.dashed) connectArgs.put("dashed", true)
            edge.color?.let { connectArgs.put("color", it) }
            connect(connectArgs)
            connected++
        }

        val sb = StringBuilder("已生成流程图：${nodes.size} 个节点、$connected 条连线（自动布局，无重叠）。")
        sb.append("节点句柄：").append(handleNames.joinToString("；"))
        if (missing.isNotEmpty()) sb.append("。以下连线引用了不存在的节点 id，已跳过：${missing.joinToString("、")}")
        sb.append(boardSummary())
        return AiToolOutput(sb.toString())
    }

    internal fun addBox(
        shape: String,
        handlePrefix: String,
        args: JSONObject,
        dimension: String = "2d",
    ): AiToolOutput {
        val x = args.optDouble("x", 0.0).toFloat()
        val y = args.optDouble("y", 0.0).toFloat()
        val reqW = args.optDouble("w", 200.0).toFloat().coerceAtLeast(24f)
        val reqH = args.optDouble("h", 96.0).toFloat().coerceAtLeast(24f)
        val angle = args.optDouble("angle", 0.0).toFloat()
        val lineStyle = WhiteboardTools.parseLineStyle(args)
        val stroke = WhiteboardTools.parseColor(
            args.optString("stroke_color").ifBlank { null }, WhiteboardTools.DEFAULT_STROKE,
        )
        val requestedFill = args.optString("fill_color").ifBlank { null }
            ?.let { WhiteboardTools.parseColor(it, WhiteboardTools.DEFAULT_STROKE) }
        // 当前 3D 绘制原语是线框。如果保留 fillColor，预览层会先画出一整块矩形底色，
        // 所以 AI 3D 工具统一忽略填充，只保留可辨识的线色。
        val fill = if (dimension == "3d") null else requestedFill
        val label = normalizeEscapedLineBreaks(args.optString("text")).trim().ifBlank { null }
        val handle = nextHandle(handlePrefix)

        // 有文字：换行并把节点自动加大到容纳文字（w/h 视为期望最小尺寸）。
        val frame: UFrame
        var wrappedLabel: List<String>? = null
        val richLabel = label?.let { measureRichLabel(it, LABEL_SIZE) }?.takeIf { it.hasFormula }
        if (richLabel != null) {
            val padH = 20f
            val padV = 16f
            frame = UFrame(
                x,
                y,
                max(reqW, richLabel.width + 2 * padH),
                max(reqH, richLabel.height + 2 * padV),
            )
        } else if (label != null) {
            val padH = 20f
            val padV = 16f
            val innerW = (reqW - 2 * padH).coerceAtLeast(LABEL_SIZE * 3)
            val lines = wrapText(label, innerW, LABEL_SIZE)
            wrappedLabel = lines
            val longest = lines.maxOf { lineWidth(it, LABEL_SIZE) }
            val labelH = lines.size * LABEL_SIZE * 1.36f
            // 菱形/椭圆的内切可用区域比外接框小得多，外框按形状放大，避免文字顶出边线
            val (factorW, factorH) = shapeLabelFactor(shape)
            val finalW = max(reqW, (longest + 2 * padH) * factorW)
            val finalH = max(reqH, (labelH + 2 * padV) * factorH)
            frame = UFrame(x, y, finalW, finalH)
        } else {
            frame = UFrame(x, y, reqW, reqH)
        }

        val shapeEl = ShapeElement(
            // The short handle is an agent-local reference (for `connect`), not a document id.
            // Every agent run starts its handle counter at 1, so persisting the handle as the
            // CanvasElement id made a second run produce rect_1/text_1 again. The editor's
            // incremental merge correctly de-duplicates by id and consequently discarded the
            // whole second run. Keep handles readable for the model, while document ids stay
            // globally unique across runs.
            id = uid(),
            pageId = pageId,
            frame = frame,
            rotation = angle,
            zIndex = zTop++,
            shape = shape,
            strokeColor = stroke,
            fillColor = fill,
            strokeWidth = 3f,
            lineStyle = lineStyle,
            dimension = dimension,
        )
        elements += shapeEl
        handles[handle] = shapeEl

        val textColor = WhiteboardTools.darkerColorOf(fill ?: stroke)
        if (richLabel != null) {
            appendRichLabel(
                layout = richLabel,
                originX = frame.left + (frame.width - richLabel.width) / 2f,
                originY = frame.top + (frame.height - richLabel.height) / 2f,
                color = textColor,
                size = LABEL_SIZE,
                rotation = angle,
                centerLines = true,
            )
        } else wrappedLabel?.let { lines ->
            val longest = lines.maxOf { lineWidth(it, LABEL_SIZE) }
            val labelW = longest + 4f
            val labelH = lines.size * LABEL_SIZE * 1.36f
            // 形状内文字颜色：用填充色的超深色（有填充时）或描边色的超深色（无填充时），
            // 保证文字在形状背景上有足够对比度，且与形状色调一致。
            elements += TextElement(
                id = uid(),
                pageId = pageId,
                frame = UFrame(
                    frame.left + (frame.width - labelW) / 2f,
                    frame.top + (frame.height - labelH) / 2f,
                    labelW,
                    labelH,
                ),
                rotation = angle,
                zIndex = zTop++,
                text = lines.joinToString("\n"),
                style = RichStyle(fontSize = LABEL_SIZE, color = textColor),
            )
        }
        return AiToolOutput(
            "已添加$shape 句柄=$handle 位置=(${frame.left.toInt()},${frame.top.toInt()}) " +
                "尺寸=(${frame.width.toInt()}×${frame.height.toInt()})" +
                boardSummary(newId = handle, newFrame = frame),
        )
    }

    internal fun addText(args: JSONObject): AiToolOutput {
        val x = args.optDouble("x", 0.0).toFloat()
        val y = args.optDouble("y", 0.0).toFloat()
        val text = normalizeEscapedLineBreaks(args.optString("text")).trim()
        require(text.isNotEmpty()) { "text 不能为空" }
        val size = args.optDouble("size", 20.0).toFloat().coerceIn(8f, 96f)
        val angle = args.optDouble("angle", 0.0).toFloat()
        val color = WhiteboardTools.parseColor(
            args.optString("color").ifBlank { null }, WhiteboardTools.DEFAULT_STROKE,
        )
        val maxWidth = args.optDouble("max_width", 0.0).toFloat()
        val richLabel = measureRichLabel(text, size)
        if (richLabel.hasFormula) {
            val pureFormula = !richLabel.hasPlainText
            val handle = nextHandle(if (pureFormula) "formula" else "text")
            appendRichLabel(
                layout = richLabel,
                originX = x,
                originY = y,
                color = color,
                size = size,
                rotation = angle,
                centerLines = false,
                firstId = uid(),
            )
            val kind = if (pureFormula) "公式" else "文字与公式"
            return AiToolOutput(
                "已添加$kind，句柄=$handle 位置=(${x.toInt()},${y.toInt()}) " +
                    "尺寸=(${richLabel.width.toInt()}×${richLabel.height.toInt()})" + boardSummary(),
            )
        }
        val lines = if (maxWidth > size) wrapText(text, maxWidth, size) else text.split('\n')
        val width = lines.maxOf { lineWidth(it, size) } + 4f
        val height = lines.size * size * 1.36f
        val handle = nextHandle("text")
        elements += TextElement(
            id = uid(),
            pageId = pageId,
            frame = UFrame(x, y, width, height),
            rotation = angle,
            zIndex = zTop++,
            text = lines.joinToString("\n"),
            style = RichStyle(fontSize = size, color = color),
        )
        return AiToolOutput("已添加文字“${text.take(20)}”，句柄=$handle" + boardSummary())
    }

    /**
     * 把一个标签预排成普通文字与公式 token。这里只估算页面坐标尺寸；真正的公式字形仍由
     * FormulaEngine 在 Compose 渲染阶段排版。这样模型即便误把 LaTeX 放进 add_text/text，
     * 端上也会稳定地产生 FormulaElement，而不是把源码原样画出来。
     */
    private fun measureRichLabel(raw: String, size: Float): MeasuredRichLabel {
        val parsed = parseRichLabel(raw)
        val gap = size * .22f
        val measuredLines = parsed.map { line ->
            val tokens = line.tokens.map { token ->
                if (token.formula) {
                    val formulaFrame = estimateFormulaFrame(0f, 0f, token.content, size)
                    MeasuredLabelToken(token, formulaFrame.width, formulaFrame.height)
                } else {
                    MeasuredLabelToken(
                        token,
                        lineWidth(token.content, size).coerceAtLeast(2f),
                        size * 1.36f,
                    )
                }
            }
            MeasuredLabelLine(
                tokens = tokens,
                width = tokens.sumOf { it.width.toDouble() }.toFloat(),
                height = tokens.maxOfOrNull { it.height } ?: size * .8f,
            )
        }.ifEmpty {
            listOf(MeasuredLabelLine(emptyList(), 0f, size * .8f))
        }
        return MeasuredRichLabel(
            lines = measuredLines,
            width = measuredLines.maxOfOrNull { it.width } ?: 0f,
            height = measuredLines.sumOf { it.height.toDouble() }.toFloat() +
                gap * (measuredLines.size - 1).coerceAtLeast(0),
            lineGap = gap,
        )
    }

    /** 将预排结果追加到场景。shape 标签居中；独立 add_text 保持左对齐。 */
    private fun appendRichLabel(
        layout: MeasuredRichLabel,
        originX: Float,
        originY: Float,
        color: Long,
        size: Float,
        rotation: Float,
        centerLines: Boolean,
        firstId: String? = null,
    ) {
        var y = originY
        var pendingFirstId = firstId
        layout.lines.forEach { line ->
            var x = originX + if (centerLines) (layout.width - line.width) / 2f else 0f
            line.tokens.forEach { token ->
                val id = pendingFirstId ?: uid()
                pendingFirstId = null
                val tokenTop = y + (line.height - token.height) / 2f
                val frame = UFrame(x, tokenTop, token.width.coerceAtLeast(2f), token.height.coerceAtLeast(2f))
                elements += if (token.source.formula) {
                    FormulaElement(
                        id = id,
                        pageId = pageId,
                        frame = frame,
                        rotation = rotation,
                        zIndex = zTop++,
                        latex = token.source.content,
                        color = color,
                    )
                } else {
                    TextElement(
                        id = id,
                        pageId = pageId,
                        frame = frame,
                        rotation = rotation,
                        zIndex = zTop++,
                        text = token.source.content,
                        style = RichStyle(fontSize = size, color = color),
                    )
                }
                x += token.width
            }
            y += line.height + layout.lineGap
        }
    }

    internal fun addSticky(args: JSONObject): AiToolOutput {
        val x = args.optDouble("x", 0.0).toFloat()
        val y = args.optDouble("y", 0.0).toFloat()
        val text = args.optString("text").trim()
        require(text.isNotEmpty()) { "text 不能为空" }
        val reqW = args.optDouble("w", 200.0).toFloat().coerceAtLeast(80f)
        val reqH = args.optDouble("h", 140.0).toFloat().coerceAtLeast(80f)
        val color = WhiteboardTools.parseColor(args.optString("color").ifBlank { null }, 0xFFFFF3B0L)
        val style = WhiteboardTools.parseStickyStyle(args.optString("style").ifBlank { null })
        // 与 UnifiedCanvas 中八种真实便签的正文 padding 对齐，装饰区不能挤占文字空间。
        // 这里使用页面坐标近似 dp；编辑器对整张便签等比缩放，因此该估算在不同缩放级别仍成立。
        val (horizontalPadding, verticalPadding) = when (style) {
            "folder" -> 32f to 60f
            "pin" -> 32f to 58f
            "paperclip" -> 32f to 62f
            "torn" -> 32f to 44f
            "speech" -> 36f to 54f
            "bookmark" -> 56f to 32f
            "notebook" -> 32f to 62f
            else -> 32f to 52f
        }
        // 便签随文字自动加高，避免长文被装饰区或底边裁掉。
        val size = 16f
        val finalW = max(reqW, size * 3 + horizontalPadding)
        val lines = wrapText(text, finalW - horizontalPadding, size)
        val neededH = lines.size * size * 1.4f + verticalPadding
        val frame = UFrame(x, y, finalW, max(reqH, neededH))
        val handle = nextHandle("note")
        elements += StickyNoteElement(
            id = uid(),
            pageId = pageId,
            frame = frame,
            zIndex = zTop++,
            text = text,
            color = color,
            style = style,
        )
        return AiToolOutput("已添加便签，句柄=$handle" + boardSummary(newId = handle, newFrame = frame))
    }

    internal fun addSticker(args: JSONObject): AiToolOutput {
        val requested = args.optString("sticker").trim()
        val asset = WhiteboardTools.resolveStickerAsset(requested) ?: run {
            val suggestions = WhiteboardTools.stickerSuggestions(requested)
                .joinToString("、") { "${it.contentDescription}(${it.id})" }
            return AiToolOutput(
                "找不到唯一贴纸“$requested”。可尝试：$suggestions；也可以换成更具体的中文名或素材 id。",
                isError = true,
            )
        }
        val x = args.optDouble("x", 0.0).toFloat()
        val y = args.optDouble("y", 0.0).toFloat()
        val width = args.optDouble("w", 140.0).toFloat().coerceIn(48f, 600f)
        val height = args.optDouble("h", 140.0).toFloat().coerceIn(48f, 600f)
        val angle = args.optDouble("angle", 0.0).toFloat()
        val frame = UFrame(x, y, width, height)
        val handle = nextHandle("sticker")
        elements += StickerElement(
            id = uid(),
            pageId = pageId,
            frame = frame,
            rotation = angle,
            zIndex = zTop++,
            sticker = asset.id,
        )
        return AiToolOutput(
            "已添加贴纸 ${asset.contentDescription}，句柄=$handle" +
                boardSummary(newId = handle, newFrame = frame),
        )
    }

    internal fun addInk(args: JSONObject): AiToolOutput {
        return addStroke(args, highlighter = false)
    }

    internal fun addHighlighter(args: JSONObject): AiToolOutput {
        return addStroke(args, highlighter = true)
    }

    private fun addStroke(args: JSONObject, highlighter: Boolean): AiToolOutput {
        val toolName = if (highlighter) "add_highlighter" else "add_ink"
        val raw = args.optJSONArray("points")
            ?: return AiToolOutput("$toolName 缺少 points 参数", isError = true)
        val pts = ArrayList<Pair<Float, Float>>(raw.length())
        for (i in 0 until raw.length()) {
            val p = raw.optJSONArray(i) ?: continue
            if (p.length() >= 2) pts += p.optDouble(0).toFloat() to p.optDouble(1).toFloat()
        }
        if (args.optBoolean("closed", false) && pts.size >= 2) pts += pts.first()
        require(pts.size >= 2) { "points 至少需要 2 个点" }
        val color = WhiteboardTools.parseColor(
            args.optString("color").ifBlank { null },
            if (highlighter) WhiteboardTools.DEFAULT_HIGHLIGHT_COLOR else WhiteboardTools.DEFAULT_STROKE,
        )
        val width = if (highlighter) {
            args.optDouble("width", 18.0).toFloat().coerceIn(4f, 64f)
        } else {
            args.optDouble("width", 3.0).toFloat().coerceIn(1f, 24f)
        }
        val opacity = if (highlighter) {
            args.optDouble("opacity", 0.35).toFloat().coerceIn(.1f, .7f)
        } else {
            1f
        }
        val minX = pts.minOf { it.first }
        val minY = pts.minOf { it.second }
        val maxX = pts.maxOf { it.first }
        val maxY = pts.maxOf { it.second }
        val pad = width
        val frame = UFrame(minX - pad, minY - pad, (maxX - minX) + pad * 2, (maxY - minY) + pad * 2)
        // 笔迹点相对 frame 原点存储，与画布 InkElement 渲染约定 (frame.left + p.x) 一致。
        val stroke = pts.map { UPoint(it.first - frame.left, it.second - frame.top) }
        val handle = nextHandle(if (highlighter) "highlight" else "ink")
        elements += InkElement(
            id = uid(),
            pageId = pageId,
            frame = frame,
            zIndex = zTop++,
            strokes = listOf(stroke),
            color = color,
            strokeWidth = width,
            opacity = opacity,
            aiGenerated = true,
            brushId = if (highlighter) LEGACY_HIGHLIGHTER_BRUSH_ID else "legacy",
        )
        val label = if (highlighter) "荧光笔迹" else "笔迹"
        return AiToolOutput("已添加$label，句柄=$handle，${pts.size} 个点" + boardSummary())
    }

    internal fun addFormula(args: JSONObject): AiToolOutput {
        val x = args.optDouble("x", 0.0).toFloat()
        val y = args.optDouble("y", 0.0).toFloat()
        val latex = stripOuterMathDelimiters(args.optString("latex"))
        require(latex.isNotEmpty()) { "latex 不能为空" }
        val size = args.optDouble("size", 26.0).toFloat().coerceIn(12f, 72f)
        val color = WhiteboardTools.parseColor(args.optString("color").ifBlank { null }, 0xFF1C1B1FL)
        val frame = estimateFormulaFrame(x, y, latex, size)
        val handle = nextHandle("formula")
        elements += FormulaElement(
            id = uid(),
            pageId = pageId,
            frame = frame,
            zIndex = zTop++,
            latex = latex,
            color = color,
        )
        return AiToolOutput(
            "已添加公式，句柄=$handle 位置=(${frame.left.toInt()},${frame.top.toInt()}) " +
                "尺寸=(${frame.width.toInt()}×${frame.height.toInt()})" +
                boardSummary(newId = handle, newFrame = frame),
        )
    }

    /**
     * 纯逻辑估算公式的元素框（此处拿不到 Compose 测量器）：
     * 数可见字符估宽、按 \\ 换行数和高结构（分式/积分/矩阵）估高。
     * 渲染端会把公式等比缩放进框内，估得略偏也只是留白，不会裁剪。
     */
    private fun estimateFormulaFrame(x: Float, y: Float, latex: String, size: Float): UFrame {
        // Keep the complete shape-label/formula path free of regular expressions. Android's
        // ICU regex implementation is not identical to the desktop JVM implementation used by
        // unit tests, and a PatternSyntaxException here would make every shape tool look broken.
        val visible = buildString(latex.length) {
            var cursor = 0
            while (cursor < latex.length) {
                val current = latex[cursor]
                if (current == '\\' && cursor + 1 < latex.length && latex[cursor + 1].isAsciiLetter()) {
                    var commandEnd = cursor + 2
                    while (commandEnd < latex.length && latex[commandEnd].isAsciiLetter()) commandEnd++
                    val command = latex.substring(cursor + 1, commandEnd)
                    if (command !in FORMULA_LAYOUT_COMMANDS_WITHOUT_GLYPH) append('口')
                    cursor = commandEnd
                } else {
                    if (current != '{' && current != '}' && current != '^' && current != '_' &&
                        current != '&' && current != '[' && current != ']'
                    ) {
                        append(current)
                    }
                    cursor++
                }
            }
        }
        var lineBreaks = 0
        var cursor = 0
        while (cursor + 1 < latex.length) {
            if (latex[cursor] == '\\' && latex[cursor + 1] == '\\') {
                lineBreaks++
                cursor += 2
            } else {
                cursor++
            }
        }
        val rows = 1 + lineBreaks
        val tall = listOf("\\frac", "\\int", "\\sum", "\\prod", "matrix", "cases", "\\lim").any { latex.contains(it) }
        val perRow = (visible.length.toFloat() / rows).coerceAtLeast(3f)
        val width = (perRow * size * .62f).coerceIn(size * 2f, pageWidth * .85f)
        val rowHeight = size * if (tall) 2.6f else 1.6f
        return UFrame(x, y, width, rows * rowHeight)
    }

    internal fun addArrow(args: JSONObject): AiToolOutput {
        val x1 = args.optDouble("x1", 0.0).toFloat()
        val y1 = args.optDouble("y1", 0.0).toFloat()
        val x2 = args.optDouble("x2", 0.0).toFloat()
        val y2 = args.optDouble("y2", 0.0).toFloat()
        val lineStyle = WhiteboardTools.parseLineStyle(args)
        val color = WhiteboardTools.parseColor(
            args.optString("color").ifBlank { null }, WhiteboardTools.DEFAULT_STROKE,
        )
        val handle = addArrowSegment(x1, y1, x2, y2, lineStyle, color)
        args.optString("label").ifBlank { null }?.let { label ->
            elements += midpointLabel(label, x1, y1, x2, y2, color)
        }
        return AiToolOutput("已添加箭头，句柄=$handle，(${x1.toInt()},${y1.toInt()})→(${x2.toInt()},${y2.toInt()})" + boardSummary())
    }

    internal fun connect(args: JSONObject): AiToolOutput {
        val from = handles[args.optString("from").trim()]
            ?: return AiToolOutput("找不到起点节点句柄：${args.optString("from")}", isError = true)
        val to = handles[args.optString("to").trim()]
            ?: return AiToolOutput("找不到终点节点句柄：${args.optString("to")}", isError = true)
        val start = borderPoint(from.frame, to.frame.centerX, to.frame.centerY)
        val end = borderPoint(to.frame, from.frame.centerX, from.frame.centerY)
        val lineStyle = WhiteboardTools.parseLineStyle(args)
        val color = WhiteboardTools.parseColor(
            args.optString("color").ifBlank { null }, WhiteboardTools.DEFAULT_STROKE,
        )
        val handle = addArrowSegment(start.first, start.second, end.first, end.second, lineStyle, color)
        args.optString("label").ifBlank { null }?.let { label ->
            elements += midpointLabel(label, start.first, start.second, end.first, end.second, color)
        }
        return AiToolOutput(
            "已连接 ${args.optString("from")} → ${args.optString("to")}（箭头已吸附到两节点边缘），句柄=$handle" +
                boardSummary(),
        )
    }

    internal fun clear(): AiToolOutput {
        // 保护：已有元素时第一次拒绝并设置 pending 标志，第二次强制执行。
        // 避免模型在画完图后误调 clear_board 导致画布突然消失；真想推倒重来时连续调两次即可。
        if (elements.isNotEmpty() && !clearPending) {
            clearPending = true
            return AiToolOutput(
                "已拒绝清空画布：当前已有 ${elements.size} 个元素。" +
                    "如果只是画完了要写正文，请不要调用 clear_board，直接写正文即可。" +
                    "如果你确实要推倒重来，请再次调用 clear_board 确认。",
                isError = true,
            )
        }
        elements.clear()
        handles.clear()
        counters.clear()
        zTop = 0
        clearPending = false
        return AiToolOutput("已清空白板")
    }

    private fun addArrowSegment(
        x1: Float, y1: Float, x2: Float, y2: Float, lineStyle: String, color: Long,
    ): String {
        val left = min(x1, x2)
        val top = min(y1, y2)
        val width = max(abs(x2 - x1), 1f)
        val height = max(abs(y2 - y1), 1f)
        val handle = nextHandle("arrow")
        elements += ShapeElement(
            id = uid(),
            pageId = pageId,
            frame = UFrame(left, top, width, height),
            zIndex = zTop++,
            shape = "arrow",
            strokeColor = color,
            strokeWidth = 3f,
            startX = x1, startY = y1, endX = x2, endY = y2,
            lineStyle = lineStyle,
        )
        return handle
    }

    private fun midpointLabel(label: String, x1: Float, y1: Float, x2: Float, y2: Float, color: Long): TextElement {
        val size = 16f
        val w = lineWidth(label, size) + 6f
        val h = size * 1.4f
        val cx = (x1 + x2) / 2f
        val cy = (y1 + y2) / 2f
        return TextElement(
            id = uid(),
            pageId = pageId,
            frame = UFrame(cx - w / 2f, cy - h / 2f, w, h),
            zIndex = zTop++,
            text = label,
            style = RichStyle(fontSize = size, color = color),
        )
    }

    /** 全部元素的整体包围盒——用于把"画了多大"回传给模型。 */
    private fun overallBounds(): UFrame? {
        if (elements.isEmpty()) return null
        val l = elements.minOf { it.frame.left }
        val t = elements.minOf { it.frame.top }
        val r = elements.maxOf { it.frame.right }
        val b = elements.maxOf { it.frame.bottom }
        return UFrame(l, t, r - l, b - t)
    }

    /**
     * 每次工具调用后回传给模型的画布现状：整体占用范围、各节点坐标尺寸、以及新元素是否与已有节点重叠。
     * 让模型据此判断"图画了多大、组件之间距离多远、有没有撞在一起"，从而规划后续排版。
     */
    private fun boardSummary(newId: String? = null, newFrame: UFrame? = null): String {
        val bounds = overallBounds() ?: return ""
        val sb = StringBuilder("\n[画布现状] ")
        sb.append("整体占用 左上(${bounds.left.toInt()},${bounds.top.toInt()})→右下(${bounds.right.toInt()},${bounds.bottom.toInt()})")
        sb.append("，即 ${bounds.width.toInt()}×${bounds.height.toInt()}（页面 ${pageWidth.toInt()}×${pageHeight.toInt()}）。")
        if (handles.isNotEmpty()) {
            sb.append("节点：")
            sb.append(
                handles.entries.take(16).joinToString("；") { (id, el) ->
                    "$id[${el.frame.left.toInt()},${el.frame.top.toInt()} ${el.frame.width.toInt()}×${el.frame.height.toInt()}]"
                },
            )
            if (handles.size > 16) sb.append(" 等共 ${handles.size} 个")
            sb.append("。")
        }
        if (newId != null && newFrame != null) {
            val overlaps = handles.filterKeys { it != newId }
                .filterValues { intersects(it.frame, newFrame) }
                .keys
            if (overlaps.isNotEmpty()) {
                sb.append("⚠️ $newId 与 ${overlaps.joinToString("、")} 重叠了，请调整坐标或尺寸让它们分开（相互间留 40+ 间距）。")
            }
        }
        return sb.toString()
    }

    private companion object {
        const val LABEL_SIZE = 20f

        /** 菱形/椭圆的内切文字区比外接框小，外框需要的放大系数（宽 to 高）。 */
        fun shapeLabelFactor(shape: String): Pair<Float, Float> = when (shape) {
            "diamond" -> 1.5f to 1.45f
            "ellipse" -> 1.25f to 1.2f
            else -> 1f to 1f
        }

        /**
         * 模型偶尔会把换行双重转义成字面量 "\\n"。这里只把真正的换行意图还原，
         * 已知以 n 开头的 LaTeX 命令必须原样保留，尤其不能把 \\nabla 拆成换行 + abla。
         */
        fun normalizeEscapedLineBreaks(raw: String): String {
            if (raw.indexOf("\\n") < 0) return raw
            val out = StringBuilder(raw.length)
            var index = 0
            while (index < raw.length) {
                if (raw[index] == '\\' && index + 1 < raw.length && raw[index + 1] == 'n') {
                    // \\n 后继续 ASCII 字母时，它属于任意 LaTeX 命令（\\nabla、\\newcommand…）；
                    // 只有结尾或后接 $、中文、空白等非 ASCII 字母时，才是模型双重转义的换行。
                    val next = raw.getOrNull(index + 2)
                    val continuesCommand = next != null && (next in 'a'..'z' || next in 'A'..'Z')
                    if (!continuesCommand) {
                        out.append('\n')
                        index += 2
                        continue
                    }
                }
                out.append(raw[index])
                index++
            }
            return out.toString()
        }

        fun parseRichLabel(raw: String): List<RichLabelLine> =
            normalizeEscapedLineBreaks(raw).split('\n').map(::parseRichLine)

        private fun parseRichLine(line: String): RichLabelLine {
            if (line.isEmpty()) return RichLabelLine(emptyList())

            data class Candidate(
                val start: Int,
                val end: Int,
                val open: String,
                val close: String,
            )

            fun isEscaped(position: Int): Boolean {
                var slashCount = 0
                var cursor = position - 1
                while (cursor >= 0 && line[cursor] == '\\') {
                    slashCount++
                    cursor--
                }
                return slashCount % 2 == 1
            }

            fun findUnescaped(token: String, from: Int): Int {
                var found = line.indexOf(token, from)
                while (found >= 0 && isEscaped(found)) found = line.indexOf(token, found + token.length)
                return found
            }

            val delimiters = listOf(
                "\$\$" to "\$\$",
                "\\(" to "\\)",
                "\\[" to "\\]",
                "\$" to "\$",
            )
            val tokens = mutableListOf<RichLabelToken>()
            var cursor = 0
            while (cursor < line.length) {
                var best: Candidate? = null
                delimiters.forEach { (open, close) ->
                    var start = findUnescaped(open, cursor)
                    while (start >= 0) {
                        // 单美元不能抢走同位置的双美元定界符。
                        if (open == "\$" && line.startsWith("\$\$", start)) {
                            start = findUnescaped(open, start + 2)
                            continue
                        }
                        val end = findUnescaped(close, start + open.length)
                        if (end >= start + open.length + 1) {
                            val candidate = Candidate(start, end, open, close)
                            if (best == null || candidate.start < best!!.start ||
                                (candidate.start == best!!.start && candidate.open.length > best!!.open.length)
                            ) {
                                best = candidate
                            }
                            break
                        }
                        start = findUnescaped(open, start + open.length)
                    }
                }

                val match = best
                if (match == null) {
                    val tail = line.substring(cursor)
                    if (tail.isNotEmpty()) tokens += RichLabelToken(tail, formula = false)
                    break
                }
                if (match.start > cursor) {
                    tokens += RichLabelToken(line.substring(cursor, match.start), formula = false)
                }
                val latex = line.substring(match.start + match.open.length, match.end).trim()
                if (latex.isNotEmpty()) tokens += RichLabelToken(latex, formula = true)
                cursor = match.end + match.close.length
            }

            // 没有显式定界符时，仅识别强 LaTeX 信号；普通下划线文本不会被误判。
            if (tokens.none { it.formula } && looksLikeBareLatex(line.trim())) {
                return RichLabelLine(listOf(RichLabelToken(stripOuterMathDelimiters(line), formula = true)))
            }
            return RichLabelLine(tokens)
        }

        private val KNOWN_LATEX_COMMANDS = setOf(
            "frac", "dfrac", "tfrac", "binom", "sqrt", "sum", "prod", "int", "oint", "lim",
            "in", "notin", "ni", "times", "div", "cdot", "pm", "mp", "le", "leq", "ge", "geq",
            "ne", "neq", "approx", "equiv", "to", "rightarrow", "leftarrow", "leftrightarrow",
            "vec", "hat", "widehat", "bar", "overline", "dot", "ddot", "tilde", "underline",
            "mathbb", "mathbf", "mathrm", "operatorname", "text", "begin", "end", "ce", "chemfig",
            "alpha", "beta", "gamma", "delta", "epsilon", "theta", "lambda", "mu", "nu", "pi",
            "rho", "sigma", "tau", "phi", "psi", "omega", "Gamma", "Delta", "Theta", "Lambda",
            "Xi", "Pi", "Sigma", "Phi", "Psi", "Omega", "nabla", "partial", "infty", "hbar",
        )

        private val FORMULA_LAYOUT_COMMANDS_WITHOUT_GLYPH = setOf(
            "ce", "text", "mathrm", "frac", "sqrt", "begin", "end",
        )

        private fun looksLikeBareLatex(value: String): Boolean {
            if (value.isBlank()) return false
            // Do not use Regex here. Android's ICU engine is stricter than java.util.regex and
            // the former script-detection pattern crashed every plain add_text/shape label on
            // the tablet before it could decide that the text was not a formula.
            var index = 0
            while (index < value.length) {
                if (value[index] == '\\' && index + 1 < value.length && value[index + 1].isAsciiLetter()) {
                    var end = index + 2
                    while (end < value.length && value[end].isAsciiLetter()) end++
                    if (value.substring(index + 1, end) in KNOWN_LATEX_COMMANDS) return true
                    index = end
                } else {
                    index++
                }
            }

            value.forEachIndexed { markerIndex, marker ->
                if (marker != '^' && marker != '_') return@forEachIndexed
                val previous = value.indexOfPreviousNonWhitespace(markerIndex - 1)
                val next = value.indexOfNextNonWhitespace(markerIndex + 1)
                if (previous < 0 || next < 0) return@forEachIndexed
                val nextChar = value[next]
                if (nextChar != '{' && !nextChar.isLetterOrDigit()) return@forEachIndexed
                if (marker == '^' || value[previous] == '}' || value[previous] == ']' || value[previous] == ')') {
                    return true
                }
                // Recognise compact x_i / H_2 notation without treating file_name as maths.
                if (value[previous].isLetterOrDigit()) {
                    var tokenStart = previous
                    while (tokenStart > 0 && value[tokenStart - 1].isLetterOrDigit()) tokenStart--
                    if (previous - tokenStart == 0) return true
                }
            }
            return false
        }

        private fun Char.isAsciiLetter(): Boolean = this in 'a'..'z' || this in 'A'..'Z'

        private fun String.indexOfPreviousNonWhitespace(from: Int): Int {
            var cursor = from
            while (cursor >= 0 && this[cursor].isWhitespace()) cursor--
            return cursor
        }

        private fun String.indexOfNextNonWhitespace(from: Int): Int {
            var cursor = from
            while (cursor < length && this[cursor].isWhitespace()) cursor++
            return cursor.takeIf { it < length } ?: -1
        }

        fun stripOuterMathDelimiters(raw: String): String {
            val value = raw.trim()
            val pairs = listOf("\$\$" to "\$\$", "\$" to "\$", "\\(" to "\\)", "\\[" to "\\]")
            val pair = pairs.firstOrNull { (open, close) ->
                value.length > open.length + close.length && value.startsWith(open) && value.endsWith(close)
            }
            return if (pair == null) value else value.substring(pair.first.length, value.length - pair.second.length).trim()
        }

        /** 单字宽度近似：CJK/全角按方块，拉丁/数字略窄。仅用于换行与布局，无需像素级精确。 */
        fun charWidth(c: Char, size: Float): Float = when {
            c == '\n' -> 0f
            c.code <= 0xFF -> size * 0.55f
            else -> size * 1.0f
        }

        fun lineWidth(line: String, size: Float): Float {
            var w = 0f
            line.forEach { w += charWidth(it, size) }
            return w
        }

        /** 按宽度逐字换行（尊重已有 \n）；CJK 与拉丁都能断，够用即可。 */
        fun wrapText(text: String, maxWidthPx: Float, size: Float): List<String> {
            val result = ArrayList<String>()
            text.split('\n').forEach { paragraph ->
                if (paragraph.isEmpty()) {
                    result += ""
                    return@forEach
                }
                val line = StringBuilder()
                var w = 0f
                paragraph.forEach { c ->
                    val cw = charWidth(c, size)
                    if (w + cw > maxWidthPx && line.isNotEmpty()) {
                        result += line.toString()
                        line.setLength(0)
                        w = 0f
                    }
                    line.append(c)
                    w += cw
                }
                result += line.toString()
            }
            return result.ifEmpty { listOf(text) }
        }

        fun intersects(a: UFrame, b: UFrame): Boolean =
            a.left < b.right && a.right > b.left && a.top < b.bottom && a.bottom > b.top

        /** 从矩形中心朝目标点方向，求与矩形边框的交点，让连线吸附到节点边缘。 */
        fun borderPoint(frame: UFrame, tx: Float, ty: Float): Pair<Float, Float> {
            val cx = frame.centerX
            val cy = frame.centerY
            val dx = tx - cx
            val dy = ty - cy
            if (dx == 0f && dy == 0f) return cx to cy
            val halfW = frame.width / 2f
            val halfH = frame.height / 2f
            val scaleX = if (dx != 0f) halfW / abs(dx) else Float.MAX_VALUE
            val scaleY = if (dy != 0f) halfH / abs(dy) else Float.MAX_VALUE
            val s = min(scaleX, scaleY)
            return (cx + dx * s) to (cy + dy * s)
        }
    }
}
