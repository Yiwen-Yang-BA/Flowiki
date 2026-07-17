package com.feng.suixinji.ui.editor

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

const val UNIFIED_DOCUMENT_SCHEMA = 2
const val DEFAULT_PAGE_WIDTH = 1000f
const val DEFAULT_PAGE_HEIGHT = 1400f

enum class EditorTool(val label: String) {
    Hand("浏览"), Pen("钢笔"), Brush("画笔"), Highlighter("荧光笔"),
    Eraser("橡皮"), Tape("遮挡带"), Lasso("套索"), Shape("形状"),
    Image("图片"), Text("文本"), Sticky("便签"), Sticker("贴纸"),
    Table("表格"), Attachment("附件"), Camera("相机"), Zoom("缩放"),
    Audio("录音"), Laser("激光笔")
}

enum class ElementKind(val label: String) {
    UserInk("墨迹"), AiInk("AI 墨迹"), Text("文本"), Table("表格"),
    Image("图片"), Carousel("图片组"), Shape("形状"), Sticky("便签"),
    Sticker("贴纸"), Tape("遮挡带"), Attachment("附件"), Audio("录音"),
    Formula("公式"), Plot("图表")
}

data class UPoint(
    val x: Float,
    val y: Float,
    val pressure: Float = 1f,
    val time: Long = 0L,
    val tilt: Float = -1f,
    val orientation: Float = -1f
)

data class UFrame(val left: Float, val top: Float, val width: Float, val height: Float) {
    val right: Float get() = left + width
    val bottom: Float get() = top + height
    val centerX: Float get() = left + width / 2f
    val centerY: Float get() = top + height / 2f
    fun translated(dx: Float, dy: Float) = copy(left = left + dx, top = top + dy)
    fun scaled(sx: Float, sy: Float) = copy(width = (width * sx).coerceAtLeast(24f), height = (height * sy).coerceAtLeast(24f))
    fun contains(x: Float, y: Float, padding: Float = 0f) =
        x >= left - padding && x <= right + padding && y >= top - padding && y <= bottom + padding
}

data class NormalizedCropRect(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top

    fun sanitized(minSize: Float = 0.06f): NormalizedCropRect {
        val minimum = minSize.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0.06f

        fun sanitizeAxis(rawStart: Float, rawEnd: Float): Pair<Float, Float> {
            var start = rawStart.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
            var end = rawEnd.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 1f
            if (start > end) {
                val swap = start
                start = end
                end = swap
            }
            if (end - start < minimum) {
                val centeredStart = ((start + end - minimum) / 2f).coerceIn(0f, 1f - minimum)
                start = centeredStart
                end = centeredStart + minimum
            }
            return start to end
        }

        val (safeLeft, safeRight) = sanitizeAxis(left, right)
        val (safeTop, safeBottom) = sanitizeAxis(top, bottom)
        return NormalizedCropRect(safeLeft, safeTop, safeRight, safeBottom)
    }

    companion object {
        val Full = NormalizedCropRect()
    }
}

data class RichStyle(
    val fontSize: Float = 18f,
    val color: Long = 0xFF202124,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val fontFamily: String = TEXT_FONT_SYSTEM,
)

sealed interface CanvasElement {
    val id: String
    val pageId: String
    val frame: UFrame
    val rotation: Float
    val zIndex: Int
    val locked: Boolean
    val kind: ElementKind
    val semanticText: String
}

data class InkElement(
    override val id: String = uid(),
    override val pageId: String,
    override val frame: UFrame,
    override val rotation: Float = 0f,
    override val zIndex: Int = 0,
    override val locked: Boolean = false,
    val strokes: List<List<UPoint>>,
    val color: Long = 0xFF202124,
    val strokeWidth: Float = 3f,
    val opacity: Float = 1f,
    val aiGenerated: Boolean = false,
    val recognizedText: String = "",
    val brushId: String = "legacy",
    val encodedInputs: String = "",
    val brushEpsilon: Float = .1f,
    val inputsArePageCoordinates: Boolean = false,
    val inputBounds: UFrame? = null
) : CanvasElement {
    override val kind = if (aiGenerated) ElementKind.AiInk else ElementKind.UserInk
    override val semanticText get() = recognizedText
}

data class TextElement(
    override val id: String = uid(),
    override val pageId: String,
    override val frame: UFrame,
    override val rotation: Float = 0f,
    override val zIndex: Int = 0,
    override val locked: Boolean = false,
    val text: String = "",
    val style: RichStyle = RichStyle(),
    val markdown: Boolean = false
) : CanvasElement {
    override val kind = ElementKind.Text
    override val semanticText get() = text
}

data class TableElement(
    override val id: String = uid(),
    override val pageId: String,
    override val frame: UFrame,
    override val rotation: Float = 0f,
    override val zIndex: Int = 0,
    override val locked: Boolean = false,
    val rows: Int = 3,
    val columns: Int = 3,
    val cells: List<String> = List(rows * columns) { "" },
    val headerRow: Boolean = true,
    val headerColumn: Boolean = true,
    val borderWidth: Float = 1.5f,
    val borderColor: Long = 0xFF5F6368,
    val fillColor: Long? = null
) : CanvasElement {
    override val kind = ElementKind.Table
    override val semanticText get() = cells.filter { it.isNotBlank() }.joinToString("\n")
}

data class FormulaElement(
    override val id: String = uid(),
    override val pageId: String,
    override val frame: UFrame,
    override val rotation: Float = 0f,
    override val zIndex: Int = 0,
    override val locked: Boolean = false,
    val latex: String = "",
    val color: Long = 0xFF1C1B1F
) : CanvasElement {
    override val kind = ElementKind.Formula
    override val semanticText get() = latex
}

data class PlotElement(
    override val id: String = uid(),
    override val pageId: String,
    override val frame: UFrame,
    override val rotation: Float = 0f,
    override val zIndex: Int = 0,
    override val locked: Boolean = false,
    /** JSON 编码的 PlotContent（标题/轴/系列/列/分析/主题）。 */
    val content: String = "",
) : CanvasElement {
    override val kind = ElementKind.Plot
    override val semanticText: String
        get() = com.feng.suixinji.ui.plot.decodePlotContent(content).title.ifBlank { "图表" }
}

data class ImageElement(
    override val id: String = uid(),
    override val pageId: String,
    override val frame: UFrame,
    override val rotation: Float = 0f,
    override val zIndex: Int = 0,
    override val locked: Boolean = false,
    val source: String,
    val caption: String = ""
) : CanvasElement {
    override val kind = ElementKind.Image
    override val semanticText get() = caption
}

data class ImageCarouselElement(
    override val id: String = uid(),
    override val pageId: String,
    override val frame: UFrame,
    override val rotation: Float = 0f,
    override val zIndex: Int = 0,
    override val locked: Boolean = false,
    val sources: List<String>,
    val query: String = ""
) : CanvasElement {
    override val kind = ElementKind.Carousel
    override val semanticText get() = query
}

data class ShapeElement(
    override val id: String = uid(),
    override val pageId: String,
    override val frame: UFrame,
    override val rotation: Float = 0f,
    override val zIndex: Int = 0,
    override val locked: Boolean = false,
    val shape: String = "rectangle",
    val strokeColor: Long = 0xFF202124,
    val fillColor: Long? = null,
    val strokeWidth: Float = 3f,
    val startX: Float? = null,
    val startY: Float? = null,
    val endX: Float? = null,
    val endY: Float? = null,
    val lineStyle: String = "solid",
    val dimension: String = "2d"
) : CanvasElement {
    override val kind = ElementKind.Shape
    override val semanticText = ""
}

data class StickyNoteElement(
    override val id: String = uid(),
    override val pageId: String,
    override val frame: UFrame,
    override val rotation: Float = 0f,
    override val zIndex: Int = 0,
    override val locked: Boolean = false,
    val text: String = "",
    val color: Long = 0xFFFFF3B0,
    val style: String = "classic"
) : CanvasElement {
    override val kind = ElementKind.Sticky
    override val semanticText get() = text
}

data class StickerElement(
    override val id: String = uid(),
    override val pageId: String,
    override val frame: UFrame,
    override val rotation: Float = 0f,
    override val zIndex: Int = 0,
    override val locked: Boolean = false,
    val sticker: String = "⭐",
    val color: Long = 0xFF6750A4,
    val style: String = "plain",
    val crop: NormalizedCropRect = NormalizedCropRect.Full
) : CanvasElement {
    override val kind = ElementKind.Sticker
    override val semanticText = ""
}

data class MaskingTapeElement(
    override val id: String = uid(),
    override val pageId: String,
    override val frame: UFrame,
    override val rotation: Float = 0f,
    override val zIndex: Int = 0,
    override val locked: Boolean = false,
    val color: Long = 0xFFE8DEF8,
    val revealed: Boolean = false
) : CanvasElement {
    override val kind = ElementKind.Tape
    override val semanticText = ""
}

data class AttachmentElement(
    override val id: String = uid(),
    override val pageId: String,
    override val frame: UFrame,
    override val rotation: Float = 0f,
    override val zIndex: Int = 0,
    override val locked: Boolean = false,
    val uri: String,
    val displayName: String
) : CanvasElement {
    override val kind = ElementKind.Attachment
    override val semanticText get() = displayName
}

data class AudioMarkerElement(
    override val id: String = uid(),
    override val pageId: String,
    override val frame: UFrame,
    override val rotation: Float = 0f,
    override val zIndex: Int = 0,
    override val locked: Boolean = false,
    val path: String,
    val durationMillis: Long = 0L
) : CanvasElement {
    override val kind = ElementKind.Audio
    override val semanticText = ""
}

data class PageV2(
    val id: String = uid(),
    val width: Float = DEFAULT_PAGE_WIDTH,
    val height: Float = DEFAULT_PAGE_HEIGHT,
    val background: String = "grid",
    val elements: List<CanvasElement> = emptyList()
)

data class DocumentV2(
    val schema: Int = UNIFIED_DOCUMENT_SCHEMA,
    val id: String = "current_note",
    val title: String = "",
    val pages: List<PageV2> = listOf(PageV2()),
    val lastTool: EditorTool = EditorTool.Hand,
    val selectionKinds: Set<ElementKind> = emptySet(),
    val defaultTextStyle: RichStyle = RichStyle(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun semanticText(): String = pages.flatMap { it.elements }
        .sortedWith(compareBy<CanvasElement> { it.pageId }.thenBy { it.frame.top }.thenBy { it.frame.left })
        .map { it.semanticText.trim() }.filter { it.isNotBlank() }.joinToString("\n")
}

fun uid(): String = UUID.randomUUID().toString()

fun CanvasElement.withFrame(newFrame: UFrame): CanvasElement = when (this) {
    is InkElement -> copy(frame = newFrame)
    is TextElement -> copy(frame = newFrame)
    is TableElement -> copy(frame = newFrame)
    is FormulaElement -> copy(frame = newFrame)
    is PlotElement -> copy(frame = newFrame)
    is ImageElement -> copy(frame = newFrame)
    is ImageCarouselElement -> copy(frame = newFrame)
    is ShapeElement -> {
        if (startX != null && startY != null && endX != null && endY != null) {
            val sx = newFrame.width / frame.width.coerceAtLeast(.001f)
            val sy = newFrame.height / frame.height.coerceAtLeast(.001f)
            copy(
                frame = newFrame,
                startX = newFrame.left + (startX - frame.left) * sx,
                startY = newFrame.top + (startY - frame.top) * sy,
                endX = newFrame.left + (endX - frame.left) * sx,
                endY = newFrame.top + (endY - frame.top) * sy
            )
        } else copy(frame = newFrame)
    }
    is StickyNoteElement -> copy(frame = newFrame)
    is StickerElement -> copy(frame = newFrame)
    is MaskingTapeElement -> copy(frame = newFrame)
    is AttachmentElement -> copy(frame = newFrame)
    is AudioMarkerElement -> copy(frame = newFrame)
}

fun CanvasElement.withLocked(value: Boolean): CanvasElement = when (this) {
    is InkElement -> copy(locked = value)
    is TextElement -> copy(locked = value)
    is TableElement -> copy(locked = value)
    is FormulaElement -> copy(locked = value)
    is PlotElement -> copy(locked = value)
    is ImageElement -> copy(locked = value)
    is ImageCarouselElement -> copy(locked = value)
    is ShapeElement -> copy(locked = value)
    is StickyNoteElement -> copy(locked = value)
    is StickerElement -> copy(locked = value)
    is MaskingTapeElement -> copy(locked = value)
    is AttachmentElement -> copy(locked = value)
    is AudioMarkerElement -> copy(locked = value)
}

fun CanvasElement.withRotation(value: Float): CanvasElement = when (this) {
    is InkElement -> copy(rotation = value)
    is TextElement -> copy(rotation = value)
    is TableElement -> copy(rotation = value)
    is FormulaElement -> copy(rotation = value)
    is PlotElement -> copy(rotation = value)
    is ImageElement -> copy(rotation = value)
    is ImageCarouselElement -> copy(rotation = value)
    is ShapeElement -> copy(rotation = value)
    is StickyNoteElement -> copy(rotation = value)
    is StickerElement -> copy(rotation = value)
    is MaskingTapeElement -> copy(rotation = value)
    is AttachmentElement -> copy(rotation = value)
    is AudioMarkerElement -> copy(rotation = value)
}

/** 首页/搜索使用的笔记摘要，从索引读取，无需解码整篇文档。 */
data class NoteSummary(
    val id: String,
    val title: String,
    val preview: String,
    val updatedAt: Long,
    val bookmarked: Boolean
)

object UnifiedDocumentStore {
    private const val PREFS = "unified_documents"
    private const val LEGACY_KEY = "current_note_v2"
    private const val NOTE_PREFIX = "note_v2_"
    private const val INDEX_KEY = "note_index_v1"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun readIndex(context: Context): JSONObject =
        runCatching { JSONObject(prefs(context).getString(INDEX_KEY, null) ?: "{}") }
            .getOrDefault(JSONObject())

    /** 旧版单笔记存储一次性迁移为多笔记存储。 */
    private fun migrateLegacy(context: Context) {
        val prefs = prefs(context)
        val raw = prefs.getString(LEGACY_KEY, null) ?: return
        runCatching {
            val document = decodeDocument(JSONObject(raw))
            if (!prefs.contains(NOTE_PREFIX + document.id)) {
                writeNote(context, document)
            }
        }
        prefs.edit().remove(LEGACY_KEY).apply()
    }

    /** 全部笔记摘要，按最近更新排序。 */
    fun listNotes(context: Context): List<NoteSummary> {
        migrateLegacy(context)
        val index = readIndex(context)
        val notes = mutableListOf<NoteSummary>()
        index.keys().forEach { id ->
            index.optJSONObject(id)?.let { entry ->
                notes += NoteSummary(
                    id = id,
                    title = entry.optString("title"),
                    preview = entry.optString("preview"),
                    updatedAt = entry.optLong("updated_at"),
                    bookmarked = entry.optBoolean("bookmarked")
                )
            }
        }
        return notes.sortedByDescending { it.updatedAt }
    }

    /** 按 id 加载；不存在时返回该 id 的空白新笔记。 */
    fun load(context: Context, noteId: String): DocumentV2 {
        migrateLegacy(context)
        prefs(context).getString(NOTE_PREFIX + noteId, null)?.let { raw ->
            runCatching { return decodeDocument(JSONObject(raw)) }
        }
        return DocumentV2(id = noteId)
    }

    fun save(context: Context, document: DocumentV2) {
        migrateLegacy(context)
        writeNote(context, document)
    }

    fun setBookmarked(context: Context, noteId: String, bookmarked: Boolean) {
        val index = readIndex(context)
        val entry = index.optJSONObject(noteId) ?: return
        entry.put("bookmarked", bookmarked)
        index.put(noteId, entry)
        prefs(context).edit().putString(INDEX_KEY, index.toString()).apply()
    }

    fun delete(context: Context, noteId: String) {
        val index = readIndex(context)
        index.remove(noteId)
        prefs(context).edit()
            .remove(NOTE_PREFIX + noteId)
            .putString(INDEX_KEY, index.toString())
            .apply()
    }

    private fun writeNote(context: Context, document: DocumentV2) {
        // 空笔记（无标题且所有页面无元素）不落盘：新建后未书写直接返回时自动丢弃
        if (document.title.isBlank() && document.pages.all { it.elements.isEmpty() }) {
            delete(context, document.id)
            return
        }
        val stamped = document.copy(updatedAt = System.currentTimeMillis())
        val semantic = document.semanticText()
        val index = readIndex(context)
        val previous = index.optJSONObject(document.id)
        index.put(document.id, JSONObject()
            .put("title", document.title.ifBlank {
                semantic.lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.take(28) ?: ""
            })
            .put("preview", semantic.replace('\n', ' ').trim().take(80))
            .put("updated_at", stamped.updatedAt)
            .put("bookmarked", previous?.optBoolean("bookmarked") ?: false))
        prefs(context).edit()
            .putString(NOTE_PREFIX + document.id, encodeDocument(stamped).toString())
            .putString(INDEX_KEY, index.toString())
            .apply()
    }


    private fun encodeDocument(document: DocumentV2) = JSONObject()
        .put("schema", UNIFIED_DOCUMENT_SCHEMA)
        .put("id", document.id).put("title", document.title)
        .put("last_tool", document.lastTool.name)
        .put("selection_kinds", JSONArray(document.selectionKinds.map { it.name }))
        .put("default_text_style", encodeStyle(document.defaultTextStyle))
        .put("updated_at", document.updatedAt)
        .put("pages", JSONArray().apply { document.pages.forEach { put(encodePage(it)) } })

    private fun encodePage(page: PageV2) = JSONObject()
        .put("id", page.id).put("width", page.width).put("height", page.height)
        .put("background", page.background)
        .put("elements", JSONArray().apply { page.elements.forEach { put(encodeElement(it)) } })

    private fun base(element: CanvasElement, type: String) = JSONObject()
        .put("type", type).put("id", element.id).put("page_id", element.pageId)
        .put("frame", JSONObject().put("left", element.frame.left).put("top", element.frame.top)
            .put("width", element.frame.width).put("height", element.frame.height))
        .put("rotation", element.rotation).put("z", element.zIndex).put("locked", element.locked)

    private fun encodeElement(element: CanvasElement): JSONObject = when (element) {
        is InkElement -> base(element, "ink").put("color", element.color).put("stroke_width", element.strokeWidth)
            .put("opacity", element.opacity).put("ai", element.aiGenerated).put("recognized", element.recognizedText)
            .put("brush_id", element.brushId).put("encoded_inputs", element.encodedInputs)
            .put("brush_epsilon", element.brushEpsilon)
            .put("inputs_page_coordinates", element.inputsArePageCoordinates)
            .put("input_bounds", element.inputBounds?.let { bounds ->
                JSONObject().put("left", bounds.left).put("top", bounds.top)
                    .put("width", bounds.width).put("height", bounds.height)
            })
            .put("strokes", JSONArray().apply { element.strokes.forEach { stroke -> put(JSONArray().apply {
                stroke.forEach { point -> put(JSONObject().put("x", point.x).put("y", point.y)
                    .put("pressure", point.pressure).put("time", point.time)
                    .put("tilt", point.tilt).put("orientation", point.orientation)) }
            }) } })
        is TextElement -> base(element, "text").put("text", element.text).put("style", encodeStyle(element.style))
            .put("markdown", element.markdown)
        is TableElement -> base(element, "table").put("rows", element.rows).put("columns", element.columns)
            .put("cells", JSONArray(element.cells)).put("header_row", element.headerRow).put("header_column", element.headerColumn)
            .put("border_width", element.borderWidth).put("border_color", element.borderColor).put("fill_color", element.fillColor)
        is FormulaElement -> base(element, "formula").put("latex", element.latex).put("color", element.color)
        is PlotElement -> base(element, "plot").put("content", element.content)
        is ImageElement -> base(element, "image").put("source", element.source).put("caption", element.caption)
        is ImageCarouselElement -> base(element, "carousel").put("sources", JSONArray(element.sources)).put("query", element.query)
        is ShapeElement -> base(element, "shape").put("shape", element.shape).put("stroke_color", element.strokeColor)
            .put("fill_color", element.fillColor).put("stroke_width", element.strokeWidth)
            .put("start_x", element.startX).put("start_y", element.startY)
            .put("end_x", element.endX).put("end_y", element.endY)
            .put("line_style", element.lineStyle).put("dimension", element.dimension)
        is StickyNoteElement -> base(element, "sticky").put("text", element.text).put("color", element.color)
            .put("style", element.style)
        is StickerElement -> base(element, "sticker").put("sticker", element.sticker)
            .put("color", element.color).put("style", element.style)
            .put("crop", element.crop.sanitized().let { crop ->
                JSONObject().put("left", crop.left).put("top", crop.top)
                    .put("right", crop.right).put("bottom", crop.bottom)
            })
        is MaskingTapeElement -> base(element, "tape").put("color", element.color).put("revealed", element.revealed)
        is AttachmentElement -> base(element, "attachment").put("uri", element.uri).put("name", element.displayName)
        is AudioMarkerElement -> base(element, "audio").put("path", element.path).put("duration", element.durationMillis)
    }

    private fun encodeStyle(style: RichStyle) = JSONObject().put("size", style.fontSize).put("color", style.color)
        .put("bold", style.bold).put("italic", style.italic).put("underline", style.underline)
        .put("font_family", normalizeTextFontFamily(style.fontFamily))

    private fun decodeDocument(json: JSONObject): DocumentV2 {
        require(json.optInt("schema") == UNIFIED_DOCUMENT_SCHEMA)
        val pages = json.optJSONArray("pages") ?: JSONArray()
        val kinds = json.optJSONArray("selection_kinds") ?: JSONArray()
        return DocumentV2(
            id = json.optString("id", "current_note"), title = json.optString("title"),
            pages = List(pages.length()) { decodePage(pages.getJSONObject(it)) }.ifEmpty { listOf(PageV2()) },
            lastTool = runCatching { EditorTool.valueOf(json.optString("last_tool")) }.getOrDefault(EditorTool.Hand),
            selectionKinds = List(kinds.length()) { kinds.optString(it) }.mapNotNull {
                runCatching { ElementKind.valueOf(it) }.getOrNull()
            }.toSet(),
            defaultTextStyle = decodeStyle(json.optJSONObject("default_text_style")),
            updatedAt = json.optLong("updated_at", System.currentTimeMillis())
        )
    }

    private fun decodePage(json: JSONObject): PageV2 {
        val elements = json.optJSONArray("elements") ?: JSONArray()
        return PageV2(
            id = json.optString("id", uid()), width = json.optDouble("width", DEFAULT_PAGE_WIDTH.toDouble()).toFloat(),
            height = json.optDouble("height", DEFAULT_PAGE_HEIGHT.toDouble()).toFloat(),
            background = json.optString("background", "grid"),
            elements = List(elements.length()) { decodeElement(elements.getJSONObject(it)) }.sortedBy { it.zIndex }
        )
    }

    private fun decodeElement(json: JSONObject): CanvasElement {
        val id = json.optString("id", uid()); val pageId = json.optString("page_id")
        val frameJson = json.optJSONObject("frame") ?: JSONObject()
        val frame = UFrame(frameJson.optDouble("left").toFloat(), frameJson.optDouble("top").toFloat(),
            frameJson.optDouble("width", 120.0).toFloat(), frameJson.optDouble("height", 80.0).toFloat())
        val rotation = json.optDouble("rotation").toFloat(); val z = json.optInt("z"); val locked = json.optBoolean("locked")
        return when (json.optString("type")) {
            "ink" -> {
                val strokes = json.optJSONArray("strokes") ?: JSONArray()
                val inputBoundsJson = json.optJSONObject("input_bounds")
                InkElement(id, pageId, frame, rotation, z, locked, List(strokes.length()) { strokeIndex ->
                    val stroke = strokes.getJSONArray(strokeIndex)
                    List(stroke.length()) { pointIndex -> stroke.getJSONObject(pointIndex).let {
                        UPoint(
                            it.optDouble("x").toFloat(), it.optDouble("y").toFloat(),
                            it.optDouble("pressure", 1.0).toFloat(), it.optLong("time"),
                            it.optDouble("tilt", -1.0).toFloat(), it.optDouble("orientation", -1.0).toFloat()
                        )
                    } }
                }, json.optLong("color", 0xFF202124), json.optDouble("stroke_width", 3.0).toFloat(),
                    json.optDouble("opacity", 1.0).toFloat(), json.optBoolean("ai"), json.optString("recognized"),
                    json.optString("brush_id", "legacy"), json.optString("encoded_inputs"),
                    json.optDouble("brush_epsilon", .1).toFloat(),
                    json.optBoolean("inputs_page_coordinates", false),
                    inputBoundsJson?.let {
                        UFrame(
                            it.optDouble("left").toFloat(), it.optDouble("top").toFloat(),
                            it.optDouble("width", 4.0).toFloat(), it.optDouble("height", 4.0).toFloat()
                        )
                    })
            }
            "text" -> TextElement(
                id, pageId, frame, rotation, z, locked, json.optString("text"),
                decodeStyle(json.optJSONObject("style")), json.optBoolean("markdown", false)
            )
            "table" -> {
                val rows = json.optInt("rows", 3); val columns = json.optInt("columns", 3); val cells = json.optJSONArray("cells") ?: JSONArray()
                TableElement(id, pageId, frame, rotation, z, locked, rows, columns, List(rows * columns) { cells.optString(it) },
                    json.optBoolean("header_row", true), json.optBoolean("header_column", true),
                    json.optDouble("border_width", 1.5).toFloat(), json.optLong("border_color", 0xFF5F6368),
                    if (json.isNull("fill_color")) null else json.optLong("fill_color"))
            }
            "formula" -> FormulaElement(id, pageId, frame, rotation, z, locked,
                json.optString("latex"), json.optLong("color", 0xFF1C1B1F))
            "plot" -> PlotElement(id, pageId, frame, rotation, z, locked, json.optString("content"))
            "image" -> ImageElement(id, pageId, frame, rotation, z, locked, json.optString("source"), json.optString("caption"))
            "carousel" -> json.optJSONArray("sources").let { sources ->
                ImageCarouselElement(id, pageId, frame, rotation, z, locked,
                    List(sources?.length() ?: 0) { sources!!.optString(it) }, json.optString("query"))
            }
            "shape" -> ShapeElement(id, pageId, frame, rotation, z, locked, json.optString("shape", "rectangle"),
                json.optLong("stroke_color", 0xFF202124), if (json.isNull("fill_color")) null else json.optLong("fill_color"),
                json.optDouble("stroke_width", 3.0).toFloat(),
                json.optFloatOrNull("start_x"), json.optFloatOrNull("start_y"),
                json.optFloatOrNull("end_x"), json.optFloatOrNull("end_y"),
                json.optString("line_style", "solid"), json.optString("dimension", "2d"))
            "sticky" -> StickyNoteElement(
                id, pageId, frame, rotation, z, locked, json.optString("text"),
                json.optLong("color", 0xFFFFF3B0), json.optString("style", "classic")
            )
            "sticker" -> {
                val cropJson = json.optJSONObject("crop")
                val crop = cropJson?.let {
                    NormalizedCropRect(
                        left = it.optDouble("left", 0.0).toFloat(),
                        top = it.optDouble("top", 0.0).toFloat(),
                        right = it.optDouble("right", 1.0).toFloat(),
                        bottom = it.optDouble("bottom", 1.0).toFloat()
                    ).sanitized()
                } ?: NormalizedCropRect.Full
                StickerElement(
                    id, pageId, frame, rotation, z, locked, json.optString("sticker", "⭐"),
                    json.optLong("color", 0xFF6750A4), json.optString("style", "plain"), crop
                )
            }
            "tape" -> MaskingTapeElement(id, pageId, frame, rotation, z, locked, json.optLong("color", 0xFFE8DEF8), json.optBoolean("revealed"))
            "attachment" -> AttachmentElement(id, pageId, frame, rotation, z, locked, json.optString("uri"), json.optString("name"))
            "audio" -> AudioMarkerElement(id, pageId, frame, rotation, z, locked, json.optString("path"), json.optLong("duration"))
            else -> TextElement(id, pageId, frame, rotation, z, locked, "")
        }
    }

    private fun decodeStyle(json: JSONObject?) = RichStyle(
        fontSize = json?.optDouble("size", 18.0)?.toFloat() ?: 18f,
        color = json?.optLong("color", 0xFF202124) ?: 0xFF202124,
        bold = json?.optBoolean("bold") ?: false,
        italic = json?.optBoolean("italic") ?: false,
        underline = json?.optBoolean("underline") ?: false,
        fontFamily = normalizeTextFontFamily(json?.optString("font_family")),
    )
}

private fun JSONObject.optFloatOrNull(name: String): Float? =
    if (!has(name) || isNull(name)) null else optDouble(name).toFloat()
