@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class
)

package com.feng.suixinji.ui.editor

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.MediaRecorder
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.filled.BorderColor
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FormatColorFill
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Backspace
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.Rectangle
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShapeLine
import androidx.compose.material.icons.filled.Stars
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.VerticalAlignBottom
import androidx.compose.material.icons.filled.VerticalAlignTop
import androidx.compose.material.icons.filled.ViewCarousel
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.BorderColor
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Backspace
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PanTool
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ShapeLine
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material.icons.outlined.ImageSearch
import androidx.compose.material.icons.outlined.Stars
import androidx.compose.material.icons.outlined.Functions
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material.icons.outlined.RadioButtonChecked
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke as DrawStroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.feng.suixinji.ai.ChatOptions
import com.feng.suixinji.ai.ModelAiClient
import com.feng.suixinji.ai.WhiteboardAgent
import com.feng.suixinji.ui.buildWhiteboardToolGuide
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

// 自定义橡皮擦图标（material-icons 1.7.8 无 Eraser，用 SVG 路径定义）
private val EraserIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "Eraser",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            fill = SolidColor(Color.Black),
            fillAlpha = 1f,
            stroke = null,
            strokeLineWidth = 0f
        ) {
            // 橡皮擦主体：倾斜的矩形块
            moveTo(16.24f, 3.56f)
            lineTo(21.19f, 8.5f)
            curveTo(21.97f, 9.28f, 21.97f, 10.55f, 21.19f, 11.33f)
            lineTo(11.5f, 21.03f)
            curveTo(10.72f, 21.81f, 9.45f, 21.81f, 8.67f, 21.03f)
            lineTo(3.72f, 16.08f)
            curveTo(2.94f, 15.3f, 2.94f, 14.03f, 3.72f, 13.25f)
            lineTo(13.41f, 3.56f)
            curveTo(14.19f, 2.78f, 15.46f, 2.78f, 16.24f, 3.56f)
            close()
            // 底部斜切面
            moveTo(7.83f, 13.0f)
            lineTo(13.0f, 18.17f)
            lineTo(19.17f, 12.0f)
            lineTo(14.0f, 6.83f)
            close()
        }
    }.build()
}

/**
 * 圈选（套索）图标：规整的 6 段虚线圆环 + 从缺口垂下的绳尾。
 * 每段圆弧扫 26°、间隔 34°，间隙预先扣除圆头笔帽两端各约半个线宽的外扩量，
 * 保证 24dp 下仍是清晰可辨的虚线圆（间隙过小时圆头一扩就连成实线）。
 * 圆心 (12, 10.5)、半径 7，各端点为预计算的三角函数坐标。
 */
private fun buildLassoIcon(strokeWidth: Float): ImageVector =
    ImageVector.Builder(
        name = "Lasso$strokeWidth",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = strokeWidth,
            strokeLineCap = androidx.compose.ui.graphics.StrokeCap.Round
        ) {
            // 顶部起，顺时针 6 段等距虚线弧（每段 26°，起点间隔 60°）
            moveTo(12f, 3.5f)
            arcTo(7f, 7f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 15.07f, y1 = 4.21f)
            moveTo(18.06f, 7.0f)
            arcTo(7f, 7f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 18.98f, y1 = 10.01f)
            moveTo(18.06f, 14.0f)
            arcTo(7f, 7f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 15.91f, y1 = 16.3f)
            moveTo(12f, 17.5f)
            arcTo(7f, 7f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 8.93f, y1 = 16.79f)
            moveTo(5.94f, 14.0f)
            arcTo(7f, 7f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 5.02f, y1 = 10.99f)
            moveTo(5.94f, 7.0f)
            arcTo(7f, 7f, 0f, isMoreThanHalf = false, isPositiveArc = true, x1 = 8.09f, y1 = 4.7f)
        }
        // 套索绳尾：衔接右下虚线段末端，向外自然垂下
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = strokeWidth,
            strokeLineCap = androidx.compose.ui.graphics.StrokeCap.Round
        ) {
            moveTo(15.91f, 16.3f)
            curveTo(16.9f, 17.4f, 17.6f, 18.9f, 17.9f, 20.5f)
        }
    }.build()

private val LassoIcon: ImageVector by lazy { buildLassoIcon(1.7f) }
private val LassoIconFilled: ImageVector by lazy { buildLassoIcon(2.2f) }

@Composable
fun UnifiedJournalEditorScreen(noteId: String, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    var document by remember(noteId) { mutableStateOf(UnifiedDocumentStore.load(context, noteId)) }
    var activePageIndex by remember { mutableIntStateOf(0) }
    var tool by remember { mutableStateOf(document.lastTool) }
    var toolPanel by remember { mutableStateOf<EditorTool?>(null) }
    var navPanel by remember { mutableStateOf<String?>(null) }
    var selection by remember { mutableStateOf(UnifiedSelection()) }
    var selectionKinds by remember { mutableStateOf(document.selectionKinds) }
    var selectLocked by remember { mutableStateOf(false) }
    var fullyEnclosed by remember { mutableStateOf(false) }
    var rectangularLasso by remember { mutableStateOf(false) }
    var penColor by remember { mutableStateOf(0xFF202124L) }
    var penWidth by remember { mutableFloatStateOf(3f) }
    var penOpacity by remember { mutableFloatStateOf(1f) }
    var eraserSize by remember { mutableFloatStateOf(14f) }
    // Kept in the document so the default used by newly-created text boxes
    // survives save/reopen and orientation changes.
    val textStyle = document.defaultTextStyle
    var shapeType by remember { mutableStateOf("rectangle") }
    var shapeLineStyle by remember { mutableStateOf("solid") }
    var shapeDimension by remember { mutableStateOf("2d") }
    var tableRows by remember { mutableIntStateOf(3) }
    var tableColumns by remember { mutableIntStateOf(3) }
    var tableHeaderRow by remember { mutableStateOf(true) }
    var tableHeaderColumn by remember { mutableStateOf(true) }
    var tableColor by remember { mutableStateOf(0xFF202124L) }
    var stickyStyle by remember { mutableStateOf("classic") }
    var stickyColor by remember { mutableStateOf(0xFFFFF3B0L) }
    var sticker by remember { mutableStateOf("⭐") }
    var stickerStyle by remember { mutableStateOf("plain") }
    var stickerColor by remember { mutableStateOf(0xFF6750A4L) }
    var pendingInsertPoint by remember { mutableStateOf(UPoint(80f, 160f)) }
    var showImageSearch by remember { mutableStateOf(false) }
    var imageSearchQuery by remember { mutableStateOf("") }
    var showAi by remember { mutableStateOf(false) }
    var aiAction by remember { mutableStateOf("提问") }
    var aiAnswer by remember { mutableStateOf("") }
    var aiSnapshot by remember { mutableStateOf<MarkdownSnapshot?>(null) }
    var aiStatus by remember { mutableStateOf<String?>(null) }
    var aiQuestion by remember { mutableStateOf("") }
    var saved by remember { mutableStateOf(true) }
    val undo = remember { mutableListOf<DocumentV2>() }
    val redo = remember { mutableListOf<DocumentV2>() }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var recordingPath by remember { mutableStateOf<String?>(null) }
    // 公式编辑器：target 为 null 表示新建，否则编辑既有元素
    var showFormulaEditor by remember { mutableStateOf(false) }
    var formulaEditorTarget by remember { mutableStateOf<FormulaElement?>(null) }
    // 图表编辑器 + 素材广场
    var showPlotEditor by remember { mutableStateOf(false) }
    var plotEditorTarget by remember { mutableStateOf<com.feng.suixinji.ui.editor.PlotElement?>(null) }
    var showPlotGallery by remember { mutableStateOf(false) }
    // 图形数字化（M7）
    var showPlotDigitizer by remember { mutableStateOf(false) }
    val formulaMeasurer = androidx.compose.ui.text.rememberTextMeasurer(cacheSize = 8)
    val screenDensity = androidx.compose.ui.platform.LocalDensity.current

    fun commit(updated: DocumentV2, history: Boolean = true) {
        if (history) {
            undo += document
            if (undo.size > 60) undo.removeAt(0)
            redo.clear()
        }
        document = updated.copy(lastTool = tool, selectionKinds = selectionKinds)
        saved = false
    }
    val pageListState = rememberLazyListState()
    fun selectPage(index: Int) {
        val target = index.coerceIn(0, document.pages.lastIndex)
        activePageIndex = target
        scope.launch { pageListState.animateScrollToItem(target) }
    }
    fun updatePage(index: Int, elements: List<CanvasElement>) {
        commit(document.copy(pages = document.pages.mapIndexed { pageIndex, page ->
            if (pageIndex == index) page.copy(elements = elements) else page
        }))
    }
    fun selectedElements(): List<CanvasElement> = document.pages.flatMap { it.elements }.filter { it.id in selection.elementIds }
    fun selectedText(): String = selectedElements().sortedWith(compareBy<CanvasElement> { it.frame.top }.thenBy { it.frame.left })
        .map { it.semanticText.trim() }.filter { it.isNotBlank() }.joinToString("\n")
    fun replaceSelected(transform: (CanvasElement) -> CanvasElement) {
        if (!selection.active) return
        commit(document.copy(pages = document.pages.map { page ->
            page.copy(elements = page.elements.map { if (it.id in selection.elementIds) transform(it) else it })
        }))
    }
    fun selectedTextElements(): List<TextElement> = selectedElements().filterIsInstance<TextElement>()
    fun effectiveTextStyle(): RichStyle = selectedTextElements().firstOrNull()?.style ?: document.defaultTextStyle
    fun applyTextStyle(updated: RichStyle) {
        val selectedTextIds = selectedTextElements().mapTo(mutableSetOf()) { it.id }
        if (selectedTextIds.isEmpty()) {
            // No selection: configure the style inherited by future text boxes.
            commit(document.copy(defaultTextStyle = updated), history = false)
        } else {
            // A mixed selection is safe: formatting applies only to TextElements.
            commit(document.copy(pages = document.pages.map { page ->
                page.copy(elements = page.elements.map { element ->
                    if (element is TextElement && element.id in selectedTextIds) {
                        element.copy(style = updated)
                    } else element
                })
            }))
        }
    }
    fun deleteSelected() {
        if (!selection.active) return
        commit(document.copy(pages = document.pages.map { page ->
            page.copy(elements = page.elements.filterNot { it.id in selection.elementIds })
        }))
        selection = UnifiedSelection()
    }
    fun duplicateSelected() {
        val ids = mutableSetOf<String>()
        commit(document.copy(pages = document.pages.map { page ->
            val copies = page.elements.filter { it.id in selection.elementIds }.map { element ->
                val copy = cloneElement(element, element.frame.translated(24f, 24f)); ids += copy.id; copy
            }
            page.copy(elements = page.elements + copies)
        }))
        selection = selection.copy(elementIds = ids)
    }
    fun addToActivePage(element: CanvasElement) {
        val index = activePageIndex.coerceIn(document.pages.indices)
        updatePage(index, document.pages[index].elements + element)
    }
    fun confirmFormula(latex: String) {
        val editing = formulaEditorTarget
        if (editing != null) {
            commit(document.copy(pages = document.pages.map { page ->
                page.copy(elements = page.elements.map {
                    if (it.id == editing.id && it is FormulaElement) it.copy(latex = latex) else it
                })
            }))
        } else {
            val index = activePageIndex.coerceIn(document.pages.indices)
            val page = document.pages[index]
            // 按公式实际宽高比估算元素框（基准字号约 34 页面单位），插入页面中上部
            val referencePx = with(screenDensity) { FORMULA_REFERENCE_FONT_SP.sp.toPx() }
            val box = layoutFormula(
                formulaMeasurer, screenDensity, latex, referencePx,
                androidx.compose.ui.graphics.Color.Black, androidx.compose.ui.graphics.Color.Red,
                display = true
            )
            val unit = 34f
            var width = if (box != null && box.width > 0f) box.width / referencePx * unit else 240f
            var height = if (box != null && box.height > 0f) box.height / referencePx * unit else 80f
            val maxWidth = page.width * .8f
            if (width > maxWidth) { height *= maxWidth / width; width = maxWidth }
            width = width.coerceAtLeast(80f); height = height.coerceAtLeast(48f)
            val created = FormulaElement(
                pageId = page.id,
                frame = UFrame((page.width - width) / 2f, page.height * .22f, width, height),
                latex = latex
            )
            addToActivePage(created)
            // 与表格一致：插入即选中，立刻显示移动/缩放/旋转套件
            selection = UnifiedSelection(page.id, setOf(created.id), emptyList(), GesturePhase.SelectionActive)
        }
        showFormulaEditor = false
        formulaEditorTarget = null
    }
    // 图表确认：编辑既有元素 / 从素材广场新建
    fun confirmPlot(content: com.feng.suixinji.ui.plot.PlotContent) {
        val editing = plotEditorTarget
        val payload = com.feng.suixinji.ui.plot.encodePlotContent(content)
        if (editing != null) {
            commit(document.copy(pages = document.pages.map { page ->
                page.copy(elements = page.elements.map {
                    if (it.id == editing.id && it is PlotElement) it.copy(content = payload) else it
                })
            }))
        } else {
            val index = activePageIndex.coerceIn(document.pages.indices)
            val page = document.pages[index]
            // 默认尺寸：页面宽度的 80%，4:3 宽高比
            val width = (page.width * 0.8f).coerceAtLeast(240f)
            val height = width * 0.75f
            val created = PlotElement(
                pageId = page.id,
                frame = UFrame((page.width - width) / 2f, page.height * 0.18f, width, height),
                content = payload,
            )
            addToActivePage(created)
            selection = UnifiedSelection(page.id, setOf(created.id), emptyList(), GesturePhase.SelectionActive)
        }
        showPlotEditor = false
        showPlotGallery = false
        plotEditorTarget = null
    }
    fun invokeAi(action: String) {
        val source = if (selectedText().isNotBlank()) selectedText() else aiQuestion.trim().ifBlank { document.semanticText() }
        if (source.isBlank()) return
        aiAction = action; aiAnswer = ""; aiSnapshot = null; aiStatus = "思考"; showAi = true
        scope.launch {
            val streamed = collectMarkdownStreamByFrame(
                stream = { onDelta -> ModelAiClient.transformStream(context, action, source, onDelta) },
                onFirstDelta = { aiStatus = "回答" },
                onFrame = { aiSnapshot = it },
            )
            aiAnswer = streamed.text
            streamed.result
                .onSuccess { aiStatus = null }
                .onFailure { aiStatus = it.message ?: "请求失败" }
        }
    }
    // AI 白板讲解：把概念直接画到当前活动页的画布上，元素随生成实时落下，整张图作为一次撤销。
    fun invokeWhiteboard() {
        val prompt = aiQuestion.trim().ifBlank { selectedText().ifBlank { document.semanticText() } }
        if (prompt.isBlank()) return
        aiAction = "白板"; aiAnswer = ""; aiSnapshot = null; aiStatus = "思考"; showAi = true
        val pageIndex = activePageIndex.coerceIn(document.pages.indices)
        val pageId = document.pages[pageIndex].id
        var firstDraw = true
        scope.launch {
            val streamed = collectMarkdownStreamByFrame(
                stream = { onDelta ->
                    runCatching {
                        WhiteboardAgent.run(
                            context = context,
                            systemPrompt = "你是随心记的白板绘图助手。请直接在当前笔记的白板上作图讲解用户的问题，" +
                                "配合简洁的中文文字说明。\n\n" + buildWhiteboardToolGuide(),
                            question = prompt,
                            history = emptyList(),
                            options = ChatOptions(),
                            includeImageSearch = false,
                            controller = null,
                            pageId = pageId,
                            scope = this,
                            drawPaceMs = 260,
                            onDelta = onDelta,
                            onBoard = { board ->
                                // 流回调运行在 IO 线程；commit 会改动主线程持有的撤销栈，切回 Main。
                                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                    val current = document.pages.getOrNull(pageIndex)?.elements
                                    val fresh = current?.let { existing ->
                                        board.filter { el -> existing.none { it.id == el.id } }
                                    }.orEmpty()
                                    if (fresh.isNotEmpty()) {
                                        val updated = document.copy(pages = document.pages.mapIndexed { i, page ->
                                            if (i == pageIndex) page.copy(elements = page.elements + fresh) else page
                                        })
                                        commit(updated, history = firstDraw)
                                        firstDraw = false
                                    }
                                }
                            },
                        )
                    }.map { it.answer }
                },
                onFirstDelta = { aiStatus = "回答" },
                onFrame = { aiSnapshot = it },
            )
            aiAnswer = streamed.text
            streamed.result
                .onSuccess { aiStatus = null }
                .onFailure { aiStatus = it.message ?: "请求失败" }
        }
    }

    LaunchedEffect(document) {
        delay(700)
        // JSON 序列化整个文档较重，放到后台线程，避免写完一笔后主线程卡顿
        val snapshot = document.copy(lastTool = tool, selectionKinds = selectionKinds)
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            UnifiedDocumentStore.save(context, snapshot)
        }
        saved = true
    }

    // ---- DIY 抠图贴纸：相册 / 拍照 / 搜图 → Google/HMS 分割 → 白描边透明贴纸 ----
    var diySearchMode by remember { mutableStateOf(false) }
    var diyProcessing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { StickerCutout.warmUp(context) }
    // 按需降采样解码：既避免整张 5000 万像素原图进内存，又保证分割输入足够清晰；
    // 相机 JPEG 常带 EXIF 方向，解码后按需旋转，否则分割输入是横躺的
    fun decodeDiyUri(uri: android.net.Uri): Bitmap? = runCatching {
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            android.graphics.BitmapFactory.decodeStream(it, null, bounds)
        }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 1280) sample *= 2
        val options = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = context.contentResolver.openInputStream(uri)?.use {
            android.graphics.BitmapFactory.decodeStream(it, null, options)
        } ?: return@runCatching null
        val orientation = runCatching {
            context.contentResolver.openInputStream(uri)?.use {
                android.media.ExifInterface(it).getAttributeInt(
                    android.media.ExifInterface.TAG_ORIENTATION,
                    android.media.ExifInterface.ORIENTATION_NORMAL
                )
            }
        }.getOrNull() ?: android.media.ExifInterface.ORIENTATION_NORMAL
        val degrees = when (orientation) {
            android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) decoded else android.graphics.Bitmap.createBitmap(
            decoded, 0, 0, decoded.width, decoded.height,
            android.graphics.Matrix().apply { postRotate(degrees) }, true
        )
    }.getOrNull()
    fun insertDiySticker(source: Bitmap?) {
        if (source == null) {
            diyProcessing = false
            android.widget.Toast.makeText(context, "没有拿到图片", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        diyProcessing = true
        scope.launch {
            try {
                val cut = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    StickerCutout.cutout(context, source)
                }
                val output = cut.getOrNull()
                val path = output?.path
                val finalPath = if (path != null) {
                    path
                } else {
                    val fallback = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        StickerCutout.saveOriginal(context, source)
                    }
                    fallback.getOrElse { error ->
                        android.util.Log.e("StickerCutout", "Unable to save fallback sticker", error)
                        android.widget.Toast.makeText(
                            context,
                            "抠图失败，原图贴纸也无法保存",
                            android.widget.Toast.LENGTH_LONG
                        ).show()
                        return@launch
                    }
                }
                val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeFile(finalPath, bounds)
                val aspect = if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                    bounds.outHeight.toFloat() / bounds.outWidth
                } else 1f
                val width = 220f
                val pageIndex = activePageIndex.coerceIn(document.pages.indices)
                val page = document.pages[pageIndex]
                val created = StickerElement(
                    pageId = page.id,
                    frame = UFrame(140f, 220f, width, (width * aspect).coerceIn(60f, 420f)),
                    sticker = finalPath
                )
                addToActivePage(created)
                selection = UnifiedSelection(page.id, setOf(created.id), emptyList(), GesturePhase.SelectionActive)
                android.widget.Toast.makeText(
                    context,
                    when (output?.engine) {
                        StickerCutout.Engine.GOOGLE_ML_KIT -> "已通过 Google ML Kit 抠出主体并生成贴纸"
                        StickerCutout.Engine.HMS_ML_KIT -> "已通过 HMS ML Kit 抠出主体并生成贴纸"
                        null -> "抠图不可用，已明确使用原图生成贴纸"
                    },
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            } finally {
                diyProcessing = false
            }
        }
    }
    val diyGalleryPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { imageUri ->
            diyProcessing = true
            scope.launch {
                val bitmap = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    decodeDiyUri(imageUri)
                }
                insertDiySticker(bitmap)
            }
        }
    }
    // TakePicture 全尺寸输出（TakePicturePreview 只回缩略图，抠出来必然模糊）
    var diyCameraUri by remember { mutableStateOf<android.net.Uri?>(null) }
    val diyCameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val captured = diyCameraUri
        if (success && captured != null) {
            diyProcessing = true
            scope.launch {
                val bitmap = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    decodeDiyUri(captured)
                }
                insertDiySticker(bitmap)
            }
        } else if (!success) {
            android.widget.Toast.makeText(context, "拍照已取消或照片保存失败", android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            runCatching { context.contentResolver.takePersistableUriPermission(it, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            val page = document.pages[activePageIndex]
            addToActivePage(ImageElement(pageId = page.id, frame = UFrame(pendingInsertPoint.x, pendingInsertPoint.y, 360f, 260f), source = it.toString()))
        }
    }
    val attachmentPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            runCatching { context.contentResolver.takePersistableUriPermission(it, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            val page = document.pages[activePageIndex]
            addToActivePage(AttachmentElement(pageId = page.id, frame = UFrame(80f, 180f, 340f, 88f), uri = it.toString(), displayName = it.lastPathSegment ?: "附件"))
        }
    }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap ->
        bitmap?.let {
            val directory = File(context.filesDir, "note_images").apply { mkdirs() }
            val file = File(directory, "camera-${System.currentTimeMillis()}.png")
            file.outputStream().use { output -> bitmap.compress(Bitmap.CompressFormat.PNG, 95, output) }
            val page = document.pages[activePageIndex]
            addToActivePage(ImageElement(pageId = page.id, frame = UFrame(pendingInsertPoint.x, pendingInsertPoint.y, 360f, 260f), source = "file://${file.absolutePath}"))
        }
    }
    val audioPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            val file = File(context.filesDir, "audio-${System.currentTimeMillis()}.m4a")
            @Suppress("DEPRECATION") val mediaRecorder = MediaRecorder().apply {
                setAudioSource(MediaRecorder.AudioSource.MIC); setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC); setOutputFile(file.absolutePath); prepare(); start()
            }
            recorder = mediaRecorder; recordingPath = file.absolutePath
        }
    }

    fun selectTool(next: EditorTool) {
        val inkTools = setOf(EditorTool.Pen, EditorTool.Brush, EditorTool.Highlighter)
        if (next in setOf(EditorTool.Shape, EditorTool.Table, EditorTool.Sticky, EditorTool.Sticker)) {
            if (tool != next) selection = UnifiedSelection()
            tool = next
            toolPanel = next
            document = document.copy(lastTool = next)
            return
        }
        if (next in inkTools && toolPanel in inkTools) {
            tool = next
            toolPanel = next
            selection = UnifiedSelection()
            return
        }
        if (tool == next) {
            // 已选中该工具：点击第二次切换面板显隐
            toolPanel = if (next in inkTools) next else if (toolPanel == next) null else next
        } else {
            // 切换到新工具：仅选中，不自动展开面板（需再点一次才展开）
            val formattingSelectedText = next == EditorTool.Text && selectedTextElements().isNotEmpty()
            tool = next
            // When a text box is selected, the first tap opens its anchored
            // formatting panel and preserves the selection. Other tools keep
            // their established activation behaviour.
            toolPanel = if (formattingSelectedText) EditorTool.Text else null
            if (!formattingSelectedText) selection = UnifiedSelection()
            if (next == EditorTool.Attachment) attachmentPicker.launch(arrayOf("*/*"))
            if (next == EditorTool.Camera) cameraLauncher.launch(null)
            if (next == EditorTool.Audio) {
                if (recorder != null) {
                    runCatching { recorder?.stop(); recorder?.release() }
                    val path = recordingPath
                    recorder = null; recordingPath = null
                    if (path != null) {
                        val page = document.pages[activePageIndex]
                        addToActivePage(AudioMarkerElement(pageId = page.id, frame = UFrame(80f, 180f, 100f, 64f), path = path))
                    }
                } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                    audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                } else audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
        document = document.copy(lastTool = next)
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.surfaceContainer) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
            val wide = maxWidth >= 840.dp
            val landscape = maxWidth > maxHeight
            Column(Modifier.fillMaxSize()) {
                EditorTopBar(
                    saved = saved, canUndo = undo.isNotEmpty(), canRedo = redo.isNotEmpty(),
                    pageIndex = activePageIndex, pageCount = document.pages.size,
                    onClose = { UnifiedDocumentStore.save(context, document); onClose() },
                    onUndo = { if (undo.isNotEmpty()) { redo += document; document = undo.removeAt(undo.lastIndex); selection = UnifiedSelection() } },
                    onRedo = { if (redo.isNotEmpty()) { undo += document; document = redo.removeAt(redo.lastIndex); selection = UnifiedSelection() } },
                    onSelectPage = ::selectPage,
                    onNav = { navPanel = if (navPanel == it) null else it; toolPanel = null },
                    onTool = ::selectTool
                )
                Box(Modifier.fillMaxSize()) {
                    LazyColumn(
                        state = pageListState,
                        modifier = Modifier.fillMaxSize(),
                        userScrollEnabled = tool == EditorTool.Hand || tool == EditorTool.Zoom,
                        contentPadding = PaddingValues(horizontal = if (wide) 48.dp else 12.dp, vertical = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(22.dp)
                    ) {
                        itemsIndexed(document.pages, key = { _, page -> page.id }) { pageIndex, page ->
                            // P5: 当前页边框颜色 + 缩放过渡
                            val isCurrent = activePageIndex == pageIndex
                            val borderColor by animateColorAsState(
                                targetValue = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
                                label = "pageBorder"
                            )
                            val borderWidth by animateFloatAsState(
                                targetValue = if (isCurrent) 2f else 1f,
                                animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
                                label = "pageBorderWidth"
                            )
                            // 编辑类工具激活时所有页面保持 1:1：钢笔的低延迟湿墨层
                            // (前缓冲 SurfaceView)不跟随 graphicsLayer 缩放，0.98 的页面
                            // 缩放会让书写位置与提交后的笔迹错位，且提交瞬间整页跳动。
                            val browsing = tool == EditorTool.Hand || tool == EditorTool.Zoom
                            val pageScale by animateFloatAsState(
                                targetValue = if (isCurrent || !browsing) 1f else 0.98f,
                                animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow),
                                label = "pageScale"
                            )
                            Surface(
                                modifier = Modifier.fillMaxWidth().aspectRatio(page.width / page.height)
                                    .graphicsLayer { scaleX = pageScale; scaleY = pageScale },
                                shape = MaterialTheme.shapes.small,
                                shadowElevation = if (isCurrent) 6.dp else 3.dp,
                                border = androidx.compose.foundation.BorderStroke(borderWidth.dp, borderColor)
                            ) {
                                UnifiedPageCanvas(
                                    page = page, tool = tool, selectionKinds = selectionKinds,
                                    selectLocked = selectLocked, fullyEnclosed = fullyEnclosed, rectangularLasso = rectangularLasso,
                                    selection = selection,
                                    penColor = penColor, penWidth = penWidth, penOpacity = penOpacity,
                                    eraserSize = eraserSize, textStyle = textStyle,
                                    shapeType = shapeType, shapeLineStyle = shapeLineStyle,
                                    shapeDimension = shapeDimension,
                                    tableRows = tableRows, tableColumns = tableColumns,
                                    tableHeaderRow = tableHeaderRow, tableHeaderColumn = tableHeaderColumn,
                                    tableColor = tableColor,
                                    stickyStyle = stickyStyle, stickyColor = stickyColor,
                                    sticker = sticker, stickerStyle = stickerStyle, stickerColor = stickerColor,
                                    onSelectionChanged = { selection = it; activePageIndex = pageIndex },
                                    onElementsChanged = { updatePage(pageIndex, it); activePageIndex = pageIndex },
                                    onRequestImage = { point ->
                                        pendingInsertPoint = point; activePageIndex = pageIndex; toolPanel = EditorTool.Image
                                    },
                                    onEditFormula = { element ->
                                        activePageIndex = pageIndex
                                        formulaEditorTarget = element
                                        showFormulaEditor = true
                                    },
                                    onEditPlot = { element ->
                                        activePageIndex = pageIndex
                                        plotEditorTarget = element
                                        showPlotEditor = true
                                    }, modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                    // M3 Expressive motion specs — 类型正确：fadeIn/Out 用 Float，expand/shrink 用 IntSize，slide 用 IntOffset
                    val effectsSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
                    val spatialIntSize = MaterialTheme.motionScheme.defaultSpatialSpec<androidx.compose.ui.unit.IntSize>()
                    val spatialIntOffset = MaterialTheme.motionScheme.defaultSpatialSpec<androidx.compose.ui.unit.IntOffset>()
                    // 底部面板从下往上展开；顶部选择栏从上往下滑入
                    val panelEnter = fadeIn(effectsSpec) + expandVertically(expandFrom = Alignment.Bottom, animationSpec = spatialIntSize)
                    val panelExit = fadeOut(effectsSpec) + shrinkVertically(shrinkTowards = Alignment.Bottom, animationSpec = spatialIntSize)
                    // 工具选项面板：贴合底部栏上方显示
                    androidx.compose.animation.AnimatedVisibility(
                        visible = toolPanel != null,
                        modifier = Modifier.align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(bottom = if (landscape) 70.dp else 84.dp)
                            .widthIn(max = 720.dp),
                        enter = panelEnter,
                        exit = panelExit
                    ) {
                        val panel = toolPanel
                        if (panel != null) ToolOptionsPanel(
                            tool = panel, selectionKinds = selectionKinds, selectLocked = selectLocked, fullyEnclosed = fullyEnclosed,
                            rectangularLasso = rectangularLasso, penColor = penColor, penWidth = penWidth, penOpacity = penOpacity,
                            eraserSize = eraserSize,
                            textStyle = effectiveTextStyle(),
                            textSelectionCount = selectedTextElements().size,
                            shapeType = shapeType,
                            shapeLineStyle = shapeLineStyle, shapeDimension = shapeDimension,
                            tableRows = tableRows, tableColumns = tableColumns,
                            tableHeaderRow = tableHeaderRow, tableHeaderColumn = tableHeaderColumn,
                            tableColor = tableColor,
                            stickyStyle = stickyStyle, stickyColor = stickyColor,
                            sticker = sticker, stickerStyle = stickerStyle, stickerColor = stickerColor,
                            onSelectionKinds = { selectionKinds = it; document = document.copy(selectionKinds = it) },
                            onSelectLocked = { selectLocked = it }, onFullyEnclosed = { fullyEnclosed = it },
                            onRectangularLasso = { rectangularLasso = it }, onPenColor = { penColor = it },
                            onPenWidth = { penWidth = it }, onPenOpacity = { penOpacity = it },
                            onEraserSize = { eraserSize = it },
                            onClearPage = { updatePage(activePageIndex, emptyList()) },
                            onTextStyle = ::applyTextStyle,
                            onShapeType = { shapeType = it }, onShapeLineStyle = { shapeLineStyle = it },
                            onShapeDimension = { shapeDimension = it },
                            onTableRows = { tableRows = it }, onTableColumns = { tableColumns = it },
                            onTableHeaderRow = { tableHeaderRow = it }, onTableHeaderColumn = { tableHeaderColumn = it },
                            onTableColor = { tableColor = it },
                            onStickyStyle = { stickyStyle = it }, onStickyColor = { stickyColor = it },
                            onSticker = { sticker = it }, onStickerStyle = { stickerStyle = it },
                            onDiyGallery = { diyGalleryPicker.launch(arrayOf("image/*")) },
                            onDiyCamera = {
                                val file = java.io.File(
                                    context.cacheDir,
                                    "diy_capture_${System.currentTimeMillis()}.jpg"
                                )
                                val uri = androidx.core.content.FileProvider.getUriForFile(
                                    context, "com.feng.suixinji.fileprovider", file
                                )
                                diyCameraUri = uri
                                diyCameraLauncher.launch(uri)
                            },
                            onDiySearch = {
                                diySearchMode = true; imageSearchQuery = ""
                                showImageSearch = true; toolPanel = null
                            },
                            onStickerColor = { stickerColor = it },
                            onUploadImage = { imagePicker.launch(arrayOf("image/*")) },
                            onSearchImage = { imageSearchQuery = selectedText(); showImageSearch = true; toolPanel = null },
                            onCamera = { cameraLauncher.launch(null) }, onDismiss = { toolPanel = null },
                            onTool = { selectTool(it) }
                        )
                    }
                    // 选择操作栏：保持顶部
                    androidx.compose.animation.AnimatedVisibility(
                        // 单个贴纸使用页内、紧贴对象的 Notewise 风格变换栏，
                        // 避免与全局选择操作栏重复。
                        visible = selection.active && selectedElements().singleOrNull() !is StickerElement,
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 8.dp).widthIn(max = 720.dp),
                        enter = fadeIn(effectsSpec) + slideInVertically(animationSpec = spatialIntOffset) { -it },
                        exit = fadeOut(effectsSpec) + slideOutVertically(animationSpec = spatialIntOffset) { -it }
                    ) {
                        SelectionActionBar(
                            locked = selectedElements().all { it.locked },
                            onDelete = ::deleteSelected,
                            onCopy = { clipboard.setText(AnnotatedString(selectedText())); },
                            onCut = { clipboard.setText(AnnotatedString(selectedText())); deleteSelected() },
                            onDuplicate = ::duplicateSelected,
                            onLock = { replaceSelected { it.withLocked(!it.locked) } },
                            onLayerMove = { move ->
                                val updated = reorderDocumentElementLayers(document, selection.elementIds, move)
                                if (updated !== document) commit(updated)
                            },
                            onRewrite = { invokeAi("改写") }, onAsk = { invokeAi("提问") },
                            onImageSearch = { imageSearchQuery = selectedText(); showImageSearch = true }
                        )
                    }
                    androidx.compose.animation.AnimatedVisibility(
                        visible = showImageSearch,
                        enter = fadeIn(effectsSpec) + expandVertically(expandFrom = Alignment.Top, animationSpec = spatialIntSize),
                        exit = fadeOut(effectsSpec) + shrinkVertically(shrinkTowards = Alignment.Top, animationSpec = spatialIntSize)
                    ) {
                        UnifiedImageSearchPanel(
                            initialQuery = imageSearchQuery,
                            onInsert = { sources, query ->
                                if (diySearchMode) {
                                    // DIY 模式：取第一张结果下载后抠图成贴纸
                                    diySearchMode = false
                                    showImageSearch = false
                                    sources.firstOrNull()?.let { url ->
                                        scope.launch {
                                            val bitmap = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                                runCatching {
                                                    java.net.URL(url).openConnection()
                                                        .apply { connectTimeout = 8_000; readTimeout = 10_000 }
                                                        .getInputStream()
                                                        .use(android.graphics.BitmapFactory::decodeStream)
                                                }.getOrNull()
                                            }
                                            insertDiySticker(bitmap)
                                        }
                                    }
                                } else {
                                    val page = document.pages[activePageIndex]
                                    val frame = selectionBounds(selectedElements()) ?: UFrame(80f, 220f, 760f, 260f)
                                    addToActivePage(ImageCarouselElement(pageId = page.id, frame = frame.copy(height = 260f), sources = sources, query = query))
                                    showImageSearch = false
                                }
                            }, onDismiss = { showImageSearch = false; diySearchMode = false },
                            modifier = Modifier.align(Alignment.TopCenter).padding(12.dp).widthIn(max = 760.dp)
                        )
                    }
                    // P4: 宽屏用 AnimatedVisibility 侧栏滑入；窄屏用 ModalBottomSheet
                    if (wide) {
                        androidx.compose.animation.AnimatedVisibility(
                            visible = showAi,
                            enter = fadeIn(effectsSpec) + slideInHorizontally(animationSpec = spatialIntOffset) { it },
                            exit = fadeOut(effectsSpec) + slideOutHorizontally(animationSpec = spatialIntOffset) { it }
                        ) {
                            AiPanel(
                                wide = true, status = aiStatus, answer = aiAnswer, snapshot = aiSnapshot, question = aiQuestion,
                                onQuestion = { aiQuestion = it }, onSubmit = { invokeAi("提问") }, onWhiteboard = { invokeWhiteboard() }, onDismiss = { showAi = false },
                                onInsertText = {
                                    if (aiAnswer.isNotBlank()) {
                                        val page = document.pages[activePageIndex]
                                        val baseFrame = selectionBounds(selectedElements())?.let { UFrame(it.left, it.bottom + 20f, maxOf(320f, it.width), 160f) }
                                            ?: UFrame(80f, 220f, 700f, 180f)
                                        val frame = markdownTextFrame(baseFrame, aiAnswer, textStyle.fontSize)
                                        addToActivePage(TextElement(
                                            pageId = page.id, frame = frame, text = aiAnswer,
                                            style = textStyle, markdown = true
                                        )); showAi = false
                                    }
                                },
                                onInsertInk = {
                                    if (aiAnswer.isNotBlank()) {
                                        val page = document.pages[activePageIndex]
                                        addToActivePage(aiTextAsInk(context, page.id, aiAnswer, selectionBounds(selectedElements())?.bottom?.plus(20f) ?: 220f, penColor))
                                        showAi = false
                                    }
                                }
                            )
                        }
                    } else if (showAi) {
                        // P4: 窄屏 AI 面板改为 ModalBottomSheet
                        val aiSheetState = rememberModalBottomSheetState()
                        val closeAi: () -> Unit = {
                            scope.launch { aiSheetState.hide() }.invokeOnCompletion { showAi = false }
                        }
                        ModalBottomSheet(
                            onDismissRequest = { showAi = false },
                            sheetState = aiSheetState,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            AiPanel(
                                wide = false, status = aiStatus, answer = aiAnswer, snapshot = aiSnapshot, question = aiQuestion,
                                onQuestion = { aiQuestion = it }, onSubmit = { invokeAi("提问") }, onWhiteboard = { invokeWhiteboard() }, onDismiss = closeAi,
                                onInsertText = {
                                    if (aiAnswer.isNotBlank()) {
                                        val page = document.pages[activePageIndex]
                                        val baseFrame = selectionBounds(selectedElements())?.let { UFrame(it.left, it.bottom + 20f, maxOf(320f, it.width), 160f) }
                                            ?: UFrame(80f, 220f, 700f, 180f)
                                        val frame = markdownTextFrame(baseFrame, aiAnswer, textStyle.fontSize)
                                        addToActivePage(TextElement(
                                            pageId = page.id, frame = frame, text = aiAnswer,
                                            style = textStyle, markdown = true
                                        )); closeAi()
                                    }
                                },
                                onInsertInk = {
                                    if (aiAnswer.isNotBlank()) {
                                        val page = document.pages[activePageIndex]
                                        addToActivePage(aiTextAsInk(context, page.id, aiAnswer, selectionBounds(selectedElements())?.bottom?.plus(20f) ?: 220f, penColor))
                                        closeAi()
                                    }
                                }
                            )
                        }
                    }

                    // P3: NavigationPanel 改为 ModalBottomSheet
                    val currentNav = navPanel
                    if (currentNav != null) {
                        val navSheetState = rememberModalBottomSheetState()
                        val closeNav: () -> Unit = {
                            scope.launch { navSheetState.hide() }.invokeOnCompletion { navPanel = null }
                        }
                        ModalBottomSheet(
                            onDismissRequest = { navPanel = null },
                            sheetState = navSheetState,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            NavigationPanel(
                                panel = currentNav, document = document, activePage = activePageIndex,
                                onSelectPage = { selectPage(it); closeNav() },
                                onDocumentChanged = ::commit,
                                onDismiss = closeNav
                            )
                        }
                    }

                    BottomFloatingToolbar(
                        tool = tool,
                        recording = recorder != null,
                        onTool = ::selectTool,
                        onAi = { aiQuestion = ""; showAi = true },
                        onFormula = { formulaEditorTarget = null; showFormulaEditor = true },
                        onPlot = { plotEditorTarget = null; showPlotGallery = true },
                        landscape = landscape,
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                    if (showFormulaEditor) {
                        FormulaEditorSheet(
                            initialLatex = formulaEditorTarget?.latex ?: "",
                            isEditing = formulaEditorTarget != null,
                            onDismiss = { showFormulaEditor = false; formulaEditorTarget = null },
                            onConfirm = ::confirmFormula
                        )
                    }
                    if (showPlotGallery) {
                        com.feng.suixinji.ui.plot.PlotGallery(
                            onDismiss = { showPlotGallery = false },
                            onSelect = { content -> confirmPlot(content) },
                            onBlank = {
                                showPlotGallery = false
                                plotEditorTarget = null
                                showPlotEditor = true
                            },
                            onDigitize = {
                                showPlotGallery = false
                                showPlotDigitizer = true
                            },
                        )
                    }
                    if (showPlotDigitizer) {
                        com.feng.suixinji.ui.plot.PlotDigitizerSheet(
                            onDismiss = { showPlotDigitizer = false },
                            onConfirm = { content ->
                                confirmPlot(content)
                                showPlotDigitizer = false
                            },
                        )
                    }
                    if (showPlotEditor) {
                        val initialContent = plotEditorTarget?.let {
                            runCatching { com.feng.suixinji.ui.plot.decodePlotContent(it.content) }
                                .getOrNull()
                        } ?: com.feng.suixinji.ui.plot.PlotContent()
                        com.feng.suixinji.ui.plot.PlotEditorSheet(
                            initialContent = initialContent,
                            isEditing = plotEditorTarget != null,
                            onDismiss = { showPlotEditor = false; plotEditorTarget = null },
                            onConfirm = { content -> confirmPlot(content) },
                        )
                    }
                    // DIY 抠图处理中遮罩：拍照/选图返回后平滑过渡，避免生硬闪跳
                    androidx.compose.animation.AnimatedVisibility(
                        visible = diyProcessing,
                        enter = fadeIn(androidx.compose.animation.core.tween(200)),
                        exit = fadeOut(androidx.compose.animation.core.tween(420)),
                        modifier = Modifier.matchParentSize()
                    ) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.scrim.copy(alpha = .32f))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = {}
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = MaterialTheme.shapes.extraLarge,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                shadowElevation = 6.dp
                            ) {
                                Row(
                                    Modifier.padding(horizontal = 24.dp, vertical = 18.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    LoadingIndicator(Modifier.size(34.dp))
                                    Text("正在抠图生成贴纸…", style = MaterialTheme.typography.titleMedium)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorTopBar(
    saved: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    pageIndex: Int,
    pageCount: Int,
    onClose: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSelectPage: (Int) -> Unit,
    onNav: (String) -> Unit,
    onTool: (EditorTool) -> Unit
) {
    var moreExpanded by remember { mutableStateOf(false) }

    // M3 标准 CenterAlignedTopAppBar：左返回，中间页码 + 保存状态，右撤销/重做/更多。
    // Scaffold 内容内边距已包含状态栏，这里置零避免双重留白。
    CenterAlignedTopAppBar(
        windowInsets = androidx.compose.foundation.layout.WindowInsets(0),
        navigationIcon = {
            IconButton(onClick = onClose, modifier = Modifier.padding(start = 4.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
            }
        },
        title = {
            // 页码本身可点击：弹出页面列表，点选即跳转并滚动到对应页面
            var pagesExpanded by remember { mutableStateOf(false) }
            Box {
                Row(
                    Modifier
                        .clip(MaterialTheme.shapes.large)
                        .clickable { pagesExpanded = true }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        "第 ${pageIndex + 1} / $pageCount 页",
                        style = MaterialTheme.typography.titleMedium
                    )
                    AnimatedContent(
                        targetState = saved,
                        contentAlignment = Alignment.Center,
                        label = "saveState",
                        modifier = Modifier.align(Alignment.CenterVertically)
                    ) { isSaved ->
                        Icon(
                            if (isSaved) Icons.Filled.CloudDone else Icons.Filled.Sync,
                            if (isSaved) "已保存" else "正在保存",
                            Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                DropdownMenu(
                    expanded = pagesExpanded,
                    onDismissRequest = { pagesExpanded = false },
                    modifier = Modifier.widthIn(min = 150.dp),
                    shape = RoundedCornerShape(16.dp),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    shadowElevation = 0.dp
                ) {
                    // 先用 heightIn 限定最大高度，再挂 verticalScroll：
                    // DropdownMenu 以无限高度测量内容，直接嵌 verticalScroll 会崩溃
                    Column(
                        Modifier
                            .heightIn(max = 320.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 4.dp, vertical = 4.dp)
                    ) {
                        repeat(pageCount) { index ->
                            VerticalMenuItem(
                                "第 ${index + 1} 页",
                                Icons.Outlined.GridView,
                                selected = index == pageIndex,
                                onClick = { pagesExpanded = false; onSelectPage(index) }
                            )
                        }
                    }
                }
            }
        },
        actions = {
            IconButton(onClick = onUndo, enabled = canUndo) {
                Icon(Icons.AutoMirrored.Filled.Undo, "撤销")
            }
            IconButton(onClick = onRedo, enabled = canRedo) {
                Icon(Icons.AutoMirrored.Filled.Redo, "重做")
            }
            Box(Modifier.padding(end = 4.dp)) {
                IconButton(onClick = { moreExpanded = true }) {
                    Icon(Icons.Filled.MoreVert, "更多")
                }
                DropdownMenu(
                    expanded = moreExpanded,
                    onDismissRequest = { moreExpanded = false },
                    modifier = Modifier.widthIn(min = 160.dp),
                    shape = RoundedCornerShape(16.dp),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    shadowElevation = 0.dp
                ) {
                    Column(Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) {
                        VerticalMenuItem("页面管理", Icons.Outlined.GridView, onClick = { moreExpanded = false; onNav("pages") })
                        VerticalMenuItem("新增页", Icons.Outlined.Add, onClick = { moreExpanded = false; onNav("add") })
                        VerticalMenuItem("搜索", Icons.Outlined.Search, onClick = { moreExpanded = false; onNav("search") })
                        VerticalMenuItem("页面设置", Icons.Outlined.Settings, onClick = { moreExpanded = false; onNav("settings") })
                        HorizontalDivider(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
                        VerticalMenuItem("遮挡带", Icons.Outlined.Visibility, onClick = { moreExpanded = false; onTool(EditorTool.Tape) })
                        VerticalMenuItem("缩放", Icons.Outlined.ZoomIn, onClick = { moreExpanded = false; onTool(EditorTool.Zoom) })
                        VerticalMenuItem("激光笔", Icons.Outlined.RadioButtonChecked, onClick = { moreExpanded = false; onTool(EditorTool.Laser) })
                    }
                }
            }
        },
        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
        )
    )
}

@Composable
private fun BottomFloatingToolbar(
    tool: EditorTool,
    recording: Boolean,
    onTool: (EditorTool) -> Unit,
    onAi: () -> Unit,
    onFormula: () -> Unit,
    onPlot: () -> Unit,
    landscape: Boolean,
    modifier: Modifier = Modifier
) {
    var insertExpanded by remember { mutableStateOf(false) }
    // M3 Expressive: 入场动画 — 从底部弹入 + 淡入
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }
    val slideFraction by animateFloatAsState(
        targetValue = if (entered) 0f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "toolbarSlide"
    )
    val toolbarAlpha by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "toolbarAlpha"
    )

    Box(
        modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(
                start = 16.dp,
                end = 16.dp,
                top = if (landscape) 4.dp else 12.dp,
                bottom = if (landscape) 2.dp else 12.dp
            )
            .graphicsLayer {
                translationY = slideFraction * 120f
                alpha = toolbarAlpha
            }
    ) {
        HorizontalFloatingToolbar(
            expanded = true,
            modifier = Modifier.align(Alignment.Center),
            colors = FloatingToolbarDefaults.standardFloatingToolbarColors()
        ) {
            Row(
                Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val inkSelected = tool in setOf(EditorTool.Pen, EditorTool.Brush, EditorTool.Highlighter)
                ToolbarIcon(Icons.Outlined.BorderColor, Icons.Filled.BorderColor, "笔迹", inkSelected, onClick = { onTool(EditorTool.Pen) })
                ToolbarIcon(EraserIcon, EraserIcon, "橡皮", tool == EditorTool.Eraser, onClick = { onTool(EditorTool.Eraser) })
                val selectSelected = tool in setOf(EditorTool.Hand, EditorTool.Lasso)
                ToolbarIcon(LassoIcon, LassoIconFilled, "圈选", selectSelected, onClick = {
                    onTool(EditorTool.Lasso)
                })
                ToolbarIcon(Icons.Outlined.TextFields, Icons.Filled.TextFields, "文本", tool == EditorTool.Text, onClick = { onTool(EditorTool.Text) })
                ToolbarIcon(Icons.Outlined.ShapeLine, Icons.Filled.ShapeLine, "形状", tool == EditorTool.Shape, onClick = { onTool(EditorTool.Shape) })

                HorizontalDivider(Modifier.height(24.dp).width(1.dp))

                ToolbarIcon(Icons.Outlined.AutoAwesome, Icons.Filled.AutoAwesome, "AI", false, onClick = onAi)

                Box {
                    ToolbarIcon(Icons.Outlined.Add, Icons.Filled.Add, "插入", false, onClick = { insertExpanded = true })
                    // DropdownMenu 是 Popup，不受父容器裁剪；必须留在加号的 Box 里，
                    // 否则会锚定到整条底栏的左端，菜单弹到屏幕左下角。
                    DropdownMenu(
                        expanded = insertExpanded,
                        onDismissRequest = { insertExpanded = false },
                        modifier = Modifier.widthIn(min = 160.dp),
                        shape = RoundedCornerShape(16.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        shadowElevation = 0.dp
                    ) {
                        Column(Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) {
                            VerticalMenuItem("图片", Icons.Outlined.Image, onClick = { insertExpanded = false; onTool(EditorTool.Image) })
                            VerticalMenuItem("拍照", Icons.Outlined.CameraAlt, onClick = { insertExpanded = false; onTool(EditorTool.Camera) })
                            VerticalMenuItem("附件", Icons.Outlined.AttachFile, onClick = { insertExpanded = false; onTool(EditorTool.Attachment) })
                            VerticalMenuItem("表格", Icons.Outlined.TableChart, onClick = { insertExpanded = false; onTool(EditorTool.Table) })
                            VerticalMenuItem("公式", Icons.Outlined.Functions, onClick = { insertExpanded = false; onFormula() })
                            VerticalMenuItem("图表", Icons.Outlined.ShowChart, onClick = { insertExpanded = false; onPlot() })
                            VerticalMenuItem("便签", Icons.Outlined.PushPin, onClick = { insertExpanded = false; onTool(EditorTool.Sticky) })
                            VerticalMenuItem("贴纸", Icons.Outlined.Stars, onClick = { insertExpanded = false; onTool(EditorTool.Sticker) })
                            VerticalMenuItem("录音", Icons.Outlined.Mic, onClick = { insertExpanded = false; onTool(EditorTool.Audio) })
                        }
                    }
                }
                if (recording) LoadingIndicator(Modifier.size(24.dp))
            }
        }
    }
}

@Composable
private fun ToolbarIcon(
    outlinedIcon: ImageVector,
    filledIcon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    enabled: Boolean = true
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    // M3 Expressive: 选中态颜色与缩放使用 spring 物理动画过渡
    val targetContainer = when {
        selected -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.8f)
        pressed -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
        else -> Color.Transparent
    }
    val targetContent = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    val containerColor by animateColorAsState(
        targetValue = targetContainer,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "container"
    )
    val contentColor by animateColorAsState(
        targetValue = targetContent,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "content"
    )
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1.1f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "iconScale"
    )

    IconButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(containerColor)
    ) {
        Icon(
            if (selected) filledIcon else outlinedIcon, label,
            modifier = Modifier.size(22.dp).graphicsLayer { scaleX = iconScale; scaleY = iconScale },
            tint = contentColor
        )
    }
}

@Composable
private fun VerticalMenuItem(
    text: String,
    icon: ImageVector,
    selected: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val containerColor = if (selected) MaterialTheme.colorScheme.tertiaryContainer else Color.Transparent
    val contentColor = if (selected) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(containerColor)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(20.dp), tint = contentColor)
        Text(text = text, style = MaterialTheme.typography.labelLarge, color = contentColor)
    }
}

@Composable
private fun ToolOptionsPanel(
    tool: EditorTool,
    selectionKinds: Set<ElementKind>, selectLocked: Boolean, fullyEnclosed: Boolean, rectangularLasso: Boolean,
    penColor: Long, penWidth: Float, penOpacity: Float, eraserSize: Float, textStyle: RichStyle,
    textSelectionCount: Int,
    shapeType: String, shapeLineStyle: String, shapeDimension: String,
    tableRows: Int, tableColumns: Int, tableHeaderRow: Boolean, tableHeaderColumn: Boolean,
    tableColor: Long, stickyStyle: String, stickyColor: Long,
    sticker: String, stickerStyle: String, stickerColor: Long,
    onSelectionKinds: (Set<ElementKind>) -> Unit, onSelectLocked: (Boolean) -> Unit, onFullyEnclosed: (Boolean) -> Unit,
    onRectangularLasso: (Boolean) -> Unit, onPenColor: (Long) -> Unit, onPenWidth: (Float) -> Unit,
    onPenOpacity: (Float) -> Unit, onEraserSize: (Float) -> Unit, onClearPage: () -> Unit,
    onTextStyle: (RichStyle) -> Unit, onShapeType: (String) -> Unit,
    onShapeLineStyle: (String) -> Unit, onShapeDimension: (String) -> Unit,
    onTableRows: (Int) -> Unit, onTableColumns: (Int) -> Unit, onTableHeaderRow: (Boolean) -> Unit,
    onTableHeaderColumn: (Boolean) -> Unit, onTableColor: (Long) -> Unit,
    onStickyStyle: (String) -> Unit, onStickyColor: (Long) -> Unit,
    onSticker: (String) -> Unit, onStickerStyle: (String) -> Unit, onStickerColor: (Long) -> Unit,
    onDiyGallery: () -> Unit, onDiyCamera: () -> Unit, onDiySearch: () -> Unit,
    onUploadImage: () -> Unit, onSearchImage: () -> Unit, onCamera: () -> Unit, onDismiss: () -> Unit,
    onTool: (EditorTool) -> Unit
) {
    val configuration = LocalConfiguration.current
    val landscape = configuration.screenWidthDp > configuration.screenHeightDp
    val panelMaxHeight = (
        configuration.screenHeightDp.dp - if (landscape) 148.dp else 180.dp
    ).coerceAtLeast(240.dp)
    val panelScroll = rememberScrollState()
    Surface(
        modifier = Modifier.heightIn(max = panelMaxHeight),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 0.dp, shadowElevation = 0.dp
    ) {
        Column(
            Modifier
                .widthIn(min = 320.dp, max = 700.dp)
                .verticalScroll(panelScroll)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tool.label, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, "关闭") }
            }
            when (tool) {
                EditorTool.Lasso -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(!rectangularLasso, { onRectangularLasso(false) }, label = { Text("自由套索") })
                        FilterChip(rectangularLasso, { onRectangularLasso(true) }, label = { Text("矩形套索") })
                    }
                    Text("选择对象类型", style = MaterialTheme.typography.labelLarge)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ElementKind.entries.forEach { kind -> FilterChip(
                            selected = kind in selectionKinds,
                            onClick = { onSelectionKinds(if (kind in selectionKinds) selectionKinds - kind else selectionKinds + kind) },
                            label = { Text(kind.label) }
                        ) }
                    }
                    ToggleRow("选择锁定对象", selectLocked, onSelectLocked)
                    ToggleRow("仅完全选择", fullyEnclosed, onFullyEnclosed)
                    FilledTonalButton(onClick = { /* selection screenshot is exported through the system share path in the full editor */ }) { Text("截图选区") }
                }
                EditorTool.Pen, EditorTool.Brush, EditorTool.Highlighter -> {
                    val pens = listOf(
                        EditorTool.Pen to "钢笔",
                        EditorTool.Brush to "画笔",
                        EditorTool.Highlighter to "荧光笔"
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                        pens.forEachIndexed { index, (value, label) ->
                            val shapes = when (index) {
                                0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                pens.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                            }
                            ToggleButton(
                                checked = tool == value,
                                onCheckedChange = { onTool(value) },
                                modifier = Modifier.weight(1f),
                                shapes = shapes
                            ) { Text(label) }
                        }
                    }
                    ColorChooser(penColor, onPenColor, allowSavedColors = true)
                    Text("粗细 ${"%.1f".format(penWidth)}")
                    Slider(penWidth, onPenWidth, valueRange = 1f..18f)
                    Text("透明度 ${(penOpacity * 100).toInt()}%")
                    Slider(penOpacity, onPenOpacity, valueRange = .15f..1f)
                }
                EditorTool.Text -> {
                    Text(
                        if (textSelectionCount > 0) "应用到已选的 $textSelectionCount 个文本框" else "用于后续新建文本框",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text("字体", style = MaterialTheme.typography.labelLarge)
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                    ) {
                        TEXT_FONT_OPTIONS.forEachIndexed { index, option ->
                            val shapes = when (index) {
                                0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                TEXT_FONT_OPTIONS.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                            }
                            ToggleButton(
                                checked = normalizeTextFontFamily(textStyle.fontFamily) == option.id,
                                onCheckedChange = { onTextStyle(textStyle.copy(fontFamily = option.id)) },
                                modifier = Modifier.weight(1f),
                                shapes = shapes,
                            ) {
                                Text(option.label, fontFamily = option.composeFamily, maxLines = 1)
                            }
                        }
                    }
                    ColorChooser(textStyle.color, { onTextStyle(textStyle.copy(color = it)) })
                    Text("字号 ${textStyle.fontSize.toInt()}")
                    Slider(textStyle.fontSize, { onTextStyle(textStyle.copy(fontSize = it)) }, valueRange = 12f..48f)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(textStyle.bold, { onTextStyle(textStyle.copy(bold = !textStyle.bold)) }, label = { Text("粗体", fontWeight = FontWeight.Bold) })
                        FilterChip(textStyle.italic, { onTextStyle(textStyle.copy(italic = !textStyle.italic)) }, label = { Text("斜体", fontStyle = FontStyle.Italic) })
                        FilterChip(textStyle.underline, { onTextStyle(textStyle.copy(underline = !textStyle.underline)) }, label = { Text("下划线", textDecoration = TextDecoration.Underline) })
                    }
                }
                EditorTool.Shape -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("图形分类", style = MaterialTheme.typography.labelLarge)
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
                    ) {
                        listOf("2d" to "2D", "3d" to "3D").forEachIndexed { index, (value, label) ->
                            ToggleButton(
                                checked = shapeDimension == value,
                                onCheckedChange = {
                                    onShapeDimension(value)
                                    val allowed = if (value == "3d") {
                                        setOf("cuboid", "sphere", "cylinder", "cone")
                                    } else {
                                        setOf("rectangle", "ellipse", "triangle", "line", "arrow")
                                    }
                                    if (shapeType !in allowed) {
                                        onShapeType(if (value == "3d") "cuboid" else "rectangle")
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                shapes = if (index == 0) {
                                    ButtonGroupDefaults.connectedLeadingButtonShapes()
                                } else ButtonGroupDefaults.connectedTrailingButtonShapes()
                            ) { Text(label) }
                        }
                    }
                    Text(if (shapeDimension == "3d") "立体图形" else "平面图形", style = MaterialTheme.typography.labelLarge)
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val shapes = if (shapeDimension == "3d") {
                            listOf(
                                "cuboid" to "长方体",
                                "sphere" to "球体",
                                "cylinder" to "圆柱体",
                                "cone" to "圆锥体"
                            )
                        } else {
                            listOf(
                                "rectangle" to "矩形",
                                "ellipse" to "椭圆",
                                "triangle" to "三角形",
                                "line" to "直线",
                                "arrow" to "箭头"
                            )
                        }
                        shapes.forEach { (value, label) ->
                            FilterChip(shapeType == value, { onShapeType(value) }, label = { Text(label) })
                        }
                    }
                    Text("线条样式", style = MaterialTheme.typography.labelLarge)
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            "solid" to "实线",
                            "dashed" to "虚线",
                            "dotted" to "点线",
                            "wavy" to "波浪"
                        ).forEach { (value, label) ->
                            FilterChip(
                                selected = shapeLineStyle == value,
                                onClick = { onShapeLineStyle(value) },
                                label = { Text(label) }
                            )
                        }
                    }
                    ColorChooser(penColor, onPenColor, allowSavedColors = true)
                }
                EditorTool.Table -> {
                    ToggleRow("标题行", tableHeaderRow, onTableHeaderRow); ToggleRow("标题列", tableHeaderColumn, onTableHeaderColumn)
                    StepperRow("行数", tableRows, 1..12, onTableRows); StepperRow("列数", tableColumns, 1..12, onTableColumns)
                    Text("表格线颜色", style = MaterialTheme.typography.labelLarge)
                    ColorChooser(tableColor, onTableColor, allowSavedColors = true)
                    Text("拖动页面空白区域划定表格范围。", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                EditorTool.Image, EditorTool.Camera -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = onUploadImage) { Icon(Icons.Filled.AddPhotoAlternate, null); Spacer(Modifier.width(6.dp)); Text("上传") }
                    FilledTonalButton(onClick = onSearchImage) { Icon(Icons.Filled.Search, null); Spacer(Modifier.width(6.dp)); Text("搜索") }
                    FilledTonalButton(onClick = onCamera) { Icon(Icons.Filled.PhotoCamera, null); Spacer(Modifier.width(6.dp)); Text("拍摄") }
                }
                EditorTool.Sticky -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("便签样式", style = MaterialTheme.typography.labelLarge)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "classic" to "经典便签", "folder" to "文件夹",
                            "pin" to "大头钉", "paperclip" to "回形针",
                            "torn" to "撕边纸", "speech" to "对话气泡",
                            "bookmark" to "书签卡", "notebook" to "线圈便签"
                        ).forEach { (value, label) ->
                            FilterChip(
                                selected = stickyStyle == value,
                                onClick = { onStickyStyle(value) },
                                label = { StickyStylePreview(value, stickyColor) },
                                modifier = Modifier
                                    .heightIn(min = 68.dp)
                                    .semantics { contentDescription = label }
                            )
                        }
                    }
                    Text("便签颜色", style = MaterialTheme.typography.labelLarge)
                    ColorChooser(stickyColor, onStickyColor, allowSavedColors = true)
                }
                EditorTool.Sticker -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val context = LocalContext.current
                    Text("DIY 抠图贴纸", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = onDiyGallery) {
                            Icon(Icons.Filled.AddPhotoAlternate, null); Spacer(Modifier.width(6.dp)); Text("相册")
                        }
                        FilledTonalButton(onClick = onDiyCamera) {
                            Icon(Icons.Filled.PhotoCamera, null); Spacer(Modifier.width(6.dp)); Text("拍照")
                        }
                        FilledTonalButton(onClick = onDiySearch) {
                            Icon(Icons.Filled.Search, null); Spacer(Modifier.width(6.dp)); Text("搜图")
                        }
                    }
                    Text(
                        "选一张照片，自动抠出主体生成透明底贴纸。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val availableCategories = remember(context) {
                        StickerCatalog.categories.filter { category ->
                            category.assets.isNotEmpty() && category.assets.all { asset ->
                                context.resources.getIdentifier(
                                    asset.id,
                                    "drawable",
                                    context.packageName
                                ) != 0
                            }
                        }
                    }
                    var category by remember(availableCategories) {
                        mutableStateOf(availableCategories.firstOrNull()?.id ?: "symbol")
                    }
                    Text("素材分类", style = MaterialTheme.typography.labelLarge)
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        (availableCategories.map { it.id to it.label } + ("symbol" to "符号"))
                            .forEach { (value, label) ->
                            FilterChip(
                                selected = category == value,
                                onClick = { category = value },
                                label = { Text(label) }
                            )
                        }
                    }
                    val assetCategory = availableCategories.firstOrNull { it.id == category }
                    if (assetCategory != null) {
                        // M3 官方 Carousel（multi-browse）呈现贴纸素材：
                        // maskClip/maskBorder 跟随遮罩变形，两端小项呈胶囊造型
                        HorizontalMultiBrowseCarousel(
                            state = rememberCarouselState { assetCategory.assets.size },
                            modifier = Modifier.fillMaxWidth().height(112.dp),
                            preferredItemWidth = 112.dp,
                            itemSpacing = 8.dp
                        ) { index ->
                            val asset = assetCategory.assets[index]
                            val assetSelected = sticker == asset.id
                            val resourceId = remember(asset.id) {
                                context.resources.getIdentifier(asset.id, "drawable", context.packageName)
                            }
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .maskClip(RoundedCornerShape(24.dp))
                                    .background(
                                        if (assetSelected) MaterialTheme.colorScheme.secondaryContainer
                                        else MaterialTheme.colorScheme.surfaceContainerLow
                                    )
                                    .maskBorder(
                                        androidx.compose.foundation.BorderStroke(
                                            if (assetSelected) 2.dp else 1.dp,
                                            if (assetSelected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.outlineVariant
                                        ),
                                        RoundedCornerShape(24.dp)
                                    )
                                    .clickable { onSticker(asset.id) },
                                contentAlignment = Alignment.Center
                            ) {
                                if (resourceId != 0) {
                                    // 位图 + High 过滤质量：修复缩略预览的边缘锯齿
                                    Image(
                                        bitmap = ImageBitmap.imageResource(resourceId),
                                        contentDescription = asset.contentDescription,
                                        modifier = Modifier.fillMaxSize().padding(12.dp),
                                        contentScale = ContentScale.Fit,
                                        filterQuality = FilterQuality.High
                                    )
                                } else {
                                    Icon(Icons.Filled.Stars, asset.contentDescription, Modifier.size(34.dp))
                                }
                            }
                        }
                    } else {
                        val symbols = listOf("⭐", "✅", "💡", "📌", "❤️", "❗", "🎯", "😊", "🔥", "🌈", "🍀", "🚀")
                        HorizontalMultiBrowseCarousel(
                            state = rememberCarouselState { symbols.size },
                            modifier = Modifier.fillMaxWidth().height(96.dp),
                            preferredItemWidth = 96.dp,
                            itemSpacing = 8.dp
                        ) { index ->
                            val value = symbols[index]
                            val symbolSelected = sticker == value
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .maskClip(RoundedCornerShape(24.dp))
                                    .background(
                                        if (symbolSelected) MaterialTheme.colorScheme.secondaryContainer
                                        else MaterialTheme.colorScheme.surfaceContainerLow
                                    )
                                    .maskBorder(
                                        androidx.compose.foundation.BorderStroke(
                                            if (symbolSelected) 2.dp else 1.dp,
                                            if (symbolSelected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.outlineVariant
                                        ),
                                        RoundedCornerShape(24.dp)
                                    )
                                    .clickable { onSticker(value) },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(value, fontSize = 34.sp)
                            }
                        }
                        Text("符号样式", style = MaterialTheme.typography.labelLarge)
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                "plain" to "无底", "circle" to "圆形",
                                "card" to "圆角", "outline" to "描边"
                            ).forEach { (value, label) ->
                                FilterChip(stickerStyle == value, { onStickerStyle(value) }, label = { Text(label) })
                            }
                        }
                    }
                }
                EditorTool.Eraser -> {
                    Text("大小 ${"%.0f".format(eraserSize)}")
                    Slider(eraserSize, onEraserSize, valueRange = 6f..80f)
                    FilledTonalButton(onClick = onClearPage) {
                        Icon(Icons.Filled.Delete, null); Spacer(Modifier.width(6.dp)); Text("清空本页")
                    }
                    Text(
                        "点按或沿墨迹滑动即可连续擦除；清空本页会移除当前页全部内容，可随时撤销。",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                EditorTool.Tape -> Text("拖动创建遮挡带；点击遮挡带可显示或再次隐藏内容。")
                EditorTool.Zoom -> Text("双指缩放，浏览工具下单指翻页。")
                EditorTool.Audio -> Text("再次点击录音按钮结束录音并在当前页插入录音标记。")
                EditorTool.Laser -> Text("拖动显示临时激光轨迹，抬笔后自动消失。")
                else -> Text("在页面中点击或拖动使用${tool.label}。")
            }
        }
    }
}

@Composable
private fun StickerAssetPreview(
    resourceName: String,
    selected: Boolean,
    contentDescription: String,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val resourceId = remember(context, resourceName) {
        context.resources.getIdentifier(resourceName, "drawable", context.packageName)
    }
    Card(
        onClick = onClick,
        modifier = Modifier
            .size(92.dp)
            .semantics { this.contentDescription = contentDescription },
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            }
        ),
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Box(Modifier.fillMaxSize().padding(8.dp), contentAlignment = Alignment.Center) {
            if (resourceId != 0) {
                Image(
                    bitmap = ImageBitmap.imageResource(resourceId),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit,
                    filterQuality = FilterQuality.High
                )
            } else {
                Icon(
                    imageVector = Icons.Filled.Stars,
                    contentDescription = null,
                    modifier = Modifier.size(34.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (selected) {
                Surface(
                    modifier = Modifier.align(Alignment.TopEnd).size(24.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary
                ) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        modifier = Modifier.padding(4.dp),
                        tint = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun StickyStylePreview(style: String, color: Long) {
    val accent = Color(color)
    val ink = if (accent.luminance() > .55f) Color(0xFF202124) else Color.White
    val darkerAccent = accent.copy(
        red = accent.red * .82f,
        green = accent.green * .82f,
        blue = accent.blue * .82f
    )
    val pinAccent = if (accent.luminance() > .42f) darkerAccent else accent.copy(
        red = (accent.red + .28f).coerceAtMost(1f),
        green = (accent.green + .28f).coerceAtMost(1f),
        blue = (accent.blue + .28f).coerceAtMost(1f)
    )
    val pinInk = if (pinAccent.luminance() > .55f) Color(0xFF202124) else Color.White

    @Composable fun PreviewLines(modifier: Modifier) {
        Canvas(modifier) {
            val stroke = 1.5.dp.toPx()
            drawLine(ink.copy(alpha = .48f), Offset(0f, size.height * .28f), Offset(size.width, size.height * .28f), stroke)
            drawLine(ink.copy(alpha = .38f), Offset(0f, size.height * .62f), Offset(size.width * .72f, size.height * .62f), stroke)
        }
    }

    Box(Modifier.size(width = 72.dp, height = 48.dp)) {
        when (style) {
            "folder" -> Box(Modifier.fillMaxSize().padding(3.dp)) {
                Canvas(Modifier.fillMaxSize()) {
                    val tabHeight = size.height * .28f
                    drawRoundRect(
                        color = darkerAccent,
                        topLeft = Offset.Zero,
                        size = androidx.compose.ui.geometry.Size(size.width * .46f, tabHeight * 1.35f),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(7.dp.toPx(), 7.dp.toPx())
                    )
                    drawRoundRect(
                        color = accent,
                        topLeft = Offset(0f, tabHeight * .58f),
                        size = androidx.compose.ui.geometry.Size(size.width, size.height - tabHeight * .58f),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(8.dp.toPx(), 8.dp.toPx())
                    )
                }
                PreviewLines(Modifier.fillMaxSize().padding(start = 10.dp, end = 9.dp, top = 17.dp, bottom = 6.dp))
            }
            "pin" -> Surface(
                modifier = Modifier.fillMaxSize().padding(3.dp),
                color = accent,
                shape = RoundedCornerShape(8.dp),
                shadowElevation = 1.dp
            ) {
                Box(Modifier.fillMaxSize()) {
                    PreviewLines(Modifier.fillMaxSize().padding(start = 10.dp, end = 9.dp, top = 18.dp, bottom = 6.dp))
                    Surface(
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 3.dp).size(17.dp),
                        shape = CircleShape,
                        color = pinAccent,
                        shadowElevation = 1.dp
                    ) {
                        Icon(
                            Icons.Filled.PushPin,
                            contentDescription = null,
                            modifier = Modifier.padding(3.dp).graphicsLayer { rotationZ = 28f },
                            tint = pinInk
                        )
                    }
                }
            }
            "paperclip" -> Surface(
                modifier = Modifier.fillMaxSize().padding(3.dp),
                color = accent,
                shape = RoundedCornerShape(7.dp),
                shadowElevation = 1.dp
            ) {
                Box(Modifier.fillMaxSize()) {
                    PreviewLines(Modifier.fillMaxSize().padding(start = 18.dp, end = 8.dp, top = 12.dp, bottom = 7.dp))
                    Icon(
                        Icons.Filled.AttachFile,
                        contentDescription = null,
                        modifier = Modifier.align(Alignment.TopStart).padding(start = 2.dp, top = 1.dp)
                            .size(22.dp).graphicsLayer { rotationZ = -24f },
                        tint = ink.copy(alpha = .82f)
                    )
                }
            }
            "torn" -> Box(Modifier.fillMaxSize().padding(3.dp)) {
                Canvas(Modifier.fillMaxSize()) {
                    val tooth = size.width / 9f
                    val edge = 3.dp.toPx()
                    val tornPath = androidx.compose.ui.graphics.Path().apply {
                        moveTo(0f, edge)
                        for (index in 0..9) {
                            lineTo(index * tooth, if (index % 2 == 0) 0f else edge * 1.8f)
                        }
                        lineTo(size.width, size.height - edge)
                        for (index in 9 downTo 0) {
                            lineTo(index * tooth, if (index % 2 == 0) size.height else size.height - edge * 1.8f)
                        }
                        close()
                    }
                    drawPath(tornPath, accent)
                }
                PreviewLines(Modifier.fillMaxSize().padding(start = 10.dp, end = 9.dp, top = 9.dp, bottom = 8.dp))
            }
            "speech" -> Box(Modifier.fillMaxSize().padding(3.dp)) {
                Canvas(Modifier.fillMaxSize()) {
                    val bodyBottom = size.height * .78f
                    drawRoundRect(
                        color = accent,
                        size = androidx.compose.ui.geometry.Size(size.width, bodyBottom),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(10.dp.toPx(), 10.dp.toPx())
                    )
                    val tail = androidx.compose.ui.graphics.Path().apply {
                        moveTo(size.width * .2f, bodyBottom - 1f)
                        lineTo(size.width * .34f, bodyBottom - 1f)
                        lineTo(size.width * .22f, size.height)
                        close()
                    }
                    drawPath(tail, accent)
                }
                PreviewLines(Modifier.fillMaxSize().padding(start = 10.dp, end = 9.dp, top = 7.dp, bottom = 15.dp))
            }
            "bookmark" -> Box(Modifier.fillMaxSize().padding(3.dp)) {
                Canvas(Modifier.fillMaxSize()) {
                    val notch = size.height * .2f
                    val bookmarkPath = androidx.compose.ui.graphics.Path().apply {
                        moveTo(7.dp.toPx(), 0f)
                        lineTo(size.width, 0f)
                        lineTo(size.width - notch, size.height / 2f)
                        lineTo(size.width, size.height)
                        lineTo(7.dp.toPx(), size.height)
                        quadraticTo(0f, size.height, 0f, size.height - 7.dp.toPx())
                        lineTo(0f, 7.dp.toPx())
                        quadraticTo(0f, 0f, 7.dp.toPx(), 0f)
                        close()
                    }
                    drawPath(bookmarkPath, accent)
                    drawRoundRect(
                        color = darkerAccent,
                        topLeft = Offset(0f, 0f),
                        size = androidx.compose.ui.geometry.Size(8.dp.toPx(), size.height),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(5.dp.toPx(), 5.dp.toPx())
                    )
                }
                PreviewLines(Modifier.fillMaxSize().padding(start = 15.dp, end = 16.dp, top = 7.dp, bottom = 7.dp))
            }
            "notebook" -> Surface(
                modifier = Modifier.fillMaxSize().padding(3.dp),
                color = accent,
                shape = RoundedCornerShape(6.dp),
                shadowElevation = 1.dp
            ) {
                Box(Modifier.fillMaxSize()) {
                    PreviewLines(Modifier.fillMaxSize().padding(start = 10.dp, end = 9.dp, top = 14.dp, bottom = 6.dp))
                    Canvas(Modifier.fillMaxWidth().height(13.dp)) {
                        val ringColor = ink.copy(alpha = .78f)
                        repeat(5) { index ->
                            val x = size.width * (index + 1) / 6f
                            drawLine(ringColor, Offset(x, 0f), Offset(x, size.height * .65f), 1.8.dp.toPx())
                            drawCircle(ringColor, 2.3.dp.toPx(), Offset(x, size.height * .68f))
                        }
                    }
                }
            }
            else -> Surface(
                modifier = Modifier.fillMaxSize().padding(3.dp),
                color = accent,
                shape = RoundedCornerShape(7.dp),
                shadowElevation = 1.dp
            ) {
                Box(Modifier.fillMaxSize()) {
                    Canvas(
                        Modifier.align(Alignment.TopCenter).padding(top = 4.dp)
                            .fillMaxWidth(.56f).height(8.dp)
                    ) {
                        drawRoundRect(
                            color = Color.White.copy(alpha = .42f),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx(), 3.dp.toPx())
                        )
                    }
                    PreviewLines(Modifier.fillMaxSize().padding(start = 10.dp, end = 9.dp, top = 14.dp, bottom = 6.dp))
                }
            }
        }
    }
}

@Composable private fun ToggleRow(label: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f)); Switch(checked, onChecked)
    }
}

@Composable private fun StepperRow(label: String, value: Int, range: IntRange, onValue: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f)); FilledTonalIconButton({ onValue((value - 1).coerceIn(range)) }) { Icon(Icons.Filled.Remove, "减少") }
        Text(value.toString(), Modifier.padding(horizontal = 14.dp), style = MaterialTheme.typography.titleMedium)
        FilledTonalIconButton({ onValue((value + 1).coerceIn(range)) }) { Icon(Icons.Filled.Add, "增加") }
    }
}

private const val BRUSH_COLOR_PREFS = "brush_color_presets"
private const val BRUSH_COLOR_KEY = "saved_colors"
private const val MAX_SAVED_BRUSH_COLORS = 6

private fun hsvColorLong(hue: Float, saturation: Float, brightness: Float): Long {
    val argb = android.graphics.Color.HSVToColor(
        floatArrayOf(hue, saturation.coerceIn(0f, 1f), brightness.coerceIn(0f, 1f))
    )
    return 0xFF000000L or (argb.toLong() and 0xFFFFFF)
}

@Composable
private fun ColorChooser(
    selected: Long,
    onColor: (Long) -> Unit,
    allowSavedColors: Boolean = false
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val landscape = configuration.screenWidthDp > configuration.screenHeightDp
    val presets = remember {
        listOf(0xFF202124L, 0xFF6750A4L, 0xFFB3261EL, 0xFF1565C0L, 0xFF2E7D32L, 0xFFFFA000L)
    }
    val preferences = remember(context) {
        context.getSharedPreferences(BRUSH_COLOR_PREFS, android.content.Context.MODE_PRIVATE)
    }
    var savedColors by remember(allowSavedColors) {
        mutableStateOf(
            if (allowSavedColors) {
                preferences.getString(BRUSH_COLOR_KEY, "")
                    .orEmpty().split(',').mapNotNull { it.toLongOrNull() }
                    .distinct().takeLast(MAX_SAVED_BRUSH_COLORS)
            } else emptyList()
        )
    }
    var showCustom by remember { mutableStateOf(false) }
    var hue by remember { mutableFloatStateOf(0f) }
    var saturation by remember { mutableFloatStateOf(1f) }
    var brightness by remember { mutableFloatStateOf(1f) }
    val displayedColors = presets + savedColors.filterNot { it in presets }
    val rainbowSelected = selected !in displayedColors

    fun persist(colors: List<Long>) {
        savedColors = colors
        preferences.edit().putString(BRUSH_COLOR_KEY, colors.joinToString(",")).apply()
    }
    fun currentHsvColor(): Long = hsvColorLong(hue, saturation, brightness)

    LaunchedEffect(selected) {
        if (currentHsvColor() != selected) {
            val hsv = FloatArray(3)
            android.graphics.Color.colorToHSV(selected.toInt(), hsv)
            hue = hsv[0]
            saturation = hsv[1]
            brightness = hsv[2]
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            displayedColors.forEach { color ->
                ExpressiveColorSwatch(
                    color = color,
                    selected = color == selected,
                    contentDescription = "选择笔刷颜色",
                    onClick = { onColor(color) }
                )
            }
            ExpressiveRainbowSwatch(
                selected = rainbowSelected || showCustom,
                onClick = { showCustom = !showCustom }
            )
        }

        AnimatedVisibility(visible = showCustom) {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                tonalElevation = 0.dp
            ) {
                val onHueChanged: (Float) -> Unit = { value ->
                    // Neutral/dark colors need usable chroma/value on the first ring tap.
                    val nextSaturation = if (saturation < .2f) .82f else saturation
                    val nextBrightness = if (brightness < .35f) .92f else brightness
                    hue = value
                    saturation = nextSaturation
                    brightness = nextBrightness
                    onColor(hsvColorLong(value, nextSaturation, nextBrightness))
                }
                val controls: @Composable (Modifier, Boolean) -> Unit = { modifier, compact ->
                    CustomColorControls(
                        selected = selected,
                        saturation = saturation,
                        brightness = brightness,
                        savedCount = savedColors.size,
                        selectedSaved = selected in savedColors,
                        allowSavedColors = allowSavedColors,
                        compact = compact,
                        onSaturation = {
                            saturation = it
                            onColor(hsvColorLong(hue, it, brightness))
                        },
                        onBrightness = {
                            brightness = it
                            onColor(hsvColorLong(hue, saturation, it))
                        },
                        onClear = { persist(emptyList()) },
                        onSave = {
                            persist((savedColors.filterNot { it == selected } + selected).takeLast(MAX_SAVED_BRUSH_COLORS))
                        },
                        modifier = modifier
                    )
                }
                if (landscape) {
                    Row(
                        Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        HueRingPicker(
                            hue = hue,
                            selectedColor = selected,
                            diameter = 156.dp,
                            onHue = onHueChanged
                        )
                        controls(Modifier.weight(1f), true)
                    }
                } else {
                    Column(
                        Modifier.fillMaxWidth().padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        HueRingPicker(
                            hue = hue,
                            selectedColor = selected,
                            diameter = 210.dp,
                            onHue = onHueChanged
                        )
                        controls(Modifier.fillMaxWidth(), false)
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomColorControls(
    selected: Long,
    saturation: Float,
    brightness: Float,
    savedCount: Int,
    selectedSaved: Boolean,
    allowSavedColors: Boolean,
    compact: Boolean,
    onSaturation: (Float) -> Unit,
    onBrightness: (Float) -> Unit,
    onClear: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier,
        verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 10.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                Modifier.size(30.dp),
                shape = CircleShape,
                color = Color(selected),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {}
            Text(
                "#%06X".format(selected and 0xFFFFFF),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.weight(1f)
            )
            if (allowSavedColors) Text(
                "已保存 $savedCount/$MAX_SAVED_BRUSH_COLORS",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text("饱和度 ${(saturation * 100).toInt()}%", Modifier.fillMaxWidth())
        Slider(value = saturation, onValueChange = onSaturation, valueRange = 0f..1f)
        Text("亮度 ${(brightness * 100).toInt()}%", Modifier.fillMaxWidth())
        Slider(value = brightness, onValueChange = onBrightness, valueRange = .05f..1f)
        if (allowSavedColors) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
            ) {
                if (savedCount > 0) OutlinedButton(onClick = onClear) { Text("清空自定义") }
                FilledTonalButton(onClick = onSave) {
                    Icon(Icons.Filled.Check, null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (selectedSaved) "已保存" else "保存颜色")
                }
            }
        }
    }
}

@Composable
private fun ExpressiveColorSwatch(
    color: Long,
    selected: Boolean,
    contentDescription: String,
    onClick: () -> Unit
) {
    val scale by animateFloatAsState(
        targetValue = if (selected) 1f else .86f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "expressiveColorScale"
    )
    val borderWidth by animateFloatAsState(
        targetValue = if (selected) 3f else 1f,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "expressiveColorBorder"
    )
    Surface(
        modifier = Modifier.size(42.dp).graphicsLayer { scaleX = scale; scaleY = scale },
        shape = CircleShape,
        color = Color(color),
        border = androidx.compose.foundation.BorderStroke(borderWidth.dp, MaterialTheme.colorScheme.outline),
        onClick = onClick
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (selected) Icon(
                Icons.Filled.Check,
                contentDescription,
                tint = if (Color(color).luminance() > .5f) Color(0xB3000000) else Color.White
            )
        }
    }
}

@Composable
private fun ExpressiveRainbowSwatch(selected: Boolean, onClick: () -> Unit) {
    val scale by animateFloatAsState(
        targetValue = if (selected) 1f else .86f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "rainbowSwatchScale"
    )
    Surface(
        modifier = Modifier.size(42.dp).graphicsLayer { scaleX = scale; scaleY = scale },
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        border = androidx.compose.foundation.BorderStroke(
            if (selected) 3.dp else 1.dp,
            MaterialTheme.colorScheme.outline
        ),
        onClick = onClick
    ) {
        RainbowRing(Modifier.fillMaxSize().padding(6.dp), "自定义颜色")
    }
}

@Composable
private fun RainbowRing(modifier: Modifier = Modifier, contentDescription: String? = null) {
    Canvas(modifier) {
        drawCircle(
            brush = androidx.compose.ui.graphics.Brush.sweepGradient(
                listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red),
                center = center
            ),
            radius = size.minDimension / 2f - 2.dp.toPx(),
            style = DrawStroke(width = 5.dp.toPx())
        )
        // Canvas has no semantics node of its own; the clickable parent carries the action.
        contentDescription?.length
    }
}

@Composable
private fun HueRingPicker(
    hue: Float,
    selectedColor: Long,
    diameter: androidx.compose.ui.unit.Dp = 210.dp,
    onHue: (Float) -> Unit
) {
    val markerSurfaceColor = MaterialTheme.colorScheme.surface
    fun hueAt(position: Offset, width: Float, height: Float): Float {
        val angle = Math.toDegrees(
            kotlin.math.atan2(
                (position.y - height / 2f).toDouble(),
                (position.x - width / 2f).toDouble()
            )
        ).toFloat()
        return (angle + 360f) % 360f
    }
    Canvas(
        Modifier
            .size(diameter)
            .pointerInput(onHue) {
                detectTapGestures { onHue(hueAt(it, size.width.toFloat(), size.height.toFloat())) }
            }
            .pointerInput(onHue) {
                detectDragGestures(
                    onDragStart = { onHue(hueAt(it, size.width.toFloat(), size.height.toFloat())) },
                    onDrag = { change, _ ->
                        onHue(hueAt(change.position, size.width.toFloat(), size.height.toFloat()))
                    }
                )
            }
    ) {
        val ringWidth = 26.dp.toPx()
        val radius = size.minDimension / 2f - ringWidth / 2f - 4.dp.toPx()
        drawCircle(
            color = Color(selectedColor),
            radius = (radius - ringWidth).coerceAtLeast(1f),
            alpha = .95f
        )
        drawCircle(
            brush = androidx.compose.ui.graphics.Brush.sweepGradient(
                listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red),
                center = center
            ),
            radius = radius,
            style = DrawStroke(width = ringWidth)
        )
        val angle = Math.toRadians(hue.toDouble())
        val marker = Offset(
            center.x + kotlin.math.cos(angle).toFloat() * radius,
            center.y + kotlin.math.sin(angle).toFloat() * radius
        )
        drawCircle(markerSurfaceColor, 10.dp.toPx(), marker)
        drawCircle(Color.hsv(hue, 1f, 1f), 7.dp.toPx(), marker)
    }
}

@Composable private fun LegacyColorChooser(selected: Long, onColor: (Long) -> Unit) {
    val presets = listOf(0xFF202124L, 0xFF6750A4L, 0xFFB3261EL, 0xFF1565C0L, 0xFF2E7D32L, 0xFFFFA000L)
    val isCustom = selected !in presets
    var showCustom by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            presets.forEach { color ->
                // P2: 选中态用 spring 弹性缩放过渡
                val isSel = color == selected
                val scale by animateFloatAsState(
                    targetValue = if (isSel) 1f else 0.86f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
                    label = "colorScale"
                )
                val borderWidth by animateFloatAsState(
                    targetValue = if (isSel) 3f else 1f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
                    label = "colorBorder"
                )
                Surface(
                    modifier = Modifier.size(42.dp).graphicsLayer { scaleX = scale; scaleY = scale },
                    shape = CircleShape, color = Color(color),
                    border = androidx.compose.foundation.BorderStroke(borderWidth.dp, MaterialTheme.colorScheme.outline),
                    onClick = { onColor(color) }
                ) {}
            }
            // 自定义调色入口：与预设色块一致的圆形按钮，选中自定义色时显示当前色
            val customScale by animateFloatAsState(
                targetValue = if (isCustom || showCustom) 1f else 0.86f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
                label = "customScale"
            )
            val customBorder by animateFloatAsState(
                targetValue = if (isCustom) 3f else 1f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
                label = "customBorder"
            )
            Surface(
                modifier = Modifier.size(42.dp).graphicsLayer { scaleX = customScale; scaleY = customScale },
                shape = CircleShape,
                color = if (isCustom) Color(selected) else MaterialTheme.colorScheme.surfaceContainerHighest,
                border = androidx.compose.foundation.BorderStroke(customBorder.dp, MaterialTheme.colorScheme.outline),
                onClick = { showCustom = !showCustom }
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Filled.Palette, "自定义调色", Modifier.size(20.dp),
                        tint = when {
                            !isCustom -> MaterialTheme.colorScheme.onSurfaceVariant
                            Color(selected).luminance() > .5f -> Color(0xB3000000)
                            else -> Color.White
                        }
                    )
                }
            }
        }
        AnimatedVisibility(visible = showCustom) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                var hue by remember { mutableFloatStateOf(0f) }
                var saturation by remember { mutableFloatStateOf(0f) }
                var brightness by remember { mutableFloatStateOf(0f) }
                fun hsvColor(): Long {
                    val argb = android.graphics.Color.HSVToColor(floatArrayOf(hue, saturation, brightness))
                    return 0xFF000000L or (argb.toLong() and 0xFFFFFF)
                }
                LaunchedEffect(selected) {
                    // 外部换色（如点击预设）时同步滑杆；自身拖动产生的回流跳过
                    if (hsvColor() != selected) {
                        val hsv = FloatArray(3)
                        android.graphics.Color.colorToHSV(selected.toInt(), hsv)
                        hue = hsv[0]; saturation = hsv[1]; brightness = hsv[2]
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        Modifier.size(28.dp), shape = CircleShape, color = Color(selected),
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {}
                    Text("#%06X".format(selected and 0xFFFFFF), style = MaterialTheme.typography.labelLarge)
                }
                Text("色相 ${hue.toInt()}°")
                Slider(hue, { hue = it; onColor(hsvColor()) }, valueRange = 0f..360f)
                Text("饱和度 ${(saturation * 100).toInt()}%")
                Slider(saturation, { saturation = it; onColor(hsvColor()) }, valueRange = 0f..1f)
                Text("明度 ${(brightness * 100).toInt()}%")
                Slider(brightness, { brightness = it; onColor(hsvColor()) }, valueRange = 0f..1f)
            }
        }
    }
}

@Composable
private fun SelectionActionBar(
    locked: Boolean,
    onDelete: () -> Unit, onCopy: () -> Unit, onCut: () -> Unit, onDuplicate: () -> Unit, onLock: () -> Unit,
    onLayerMove: (ElementLayerMove) -> Unit,
    onRewrite: () -> Unit, onAsk: () -> Unit, onImageSearch: () -> Unit
) {
    // P1: 改为 HorizontalFloatingToolbar 风格，与底部工具栏统一容器
    HorizontalFloatingToolbar(
        expanded = true,
        colors = FloatingToolbarDefaults.standardFloatingToolbarColors()
    ) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ToolbarIcon(Icons.Outlined.Delete, Icons.Filled.Delete, "删除", false, onDelete)
            ToolbarIcon(Icons.Filled.ContentCopy, Icons.Filled.ContentCopy, "复制", false, onCopy)
            ToolbarIcon(Icons.Filled.ContentCut, Icons.Filled.ContentCut, "剪切", false, onCut)
            ToolbarIcon(Icons.Outlined.Add, Icons.Filled.Add, "重复", false, onDuplicate)
            ToolbarIcon(Icons.Filled.Lock, Icons.Filled.Lock, if (locked) "解锁" else "锁定", locked, onLock)
            Box {
                var layerMenuExpanded by remember { mutableStateOf(false) }
                ToolbarIcon(
                    Icons.Filled.Layers,
                    Icons.Filled.Layers,
                    "图层",
                    layerMenuExpanded,
                    onClick = { layerMenuExpanded = true }
                )
                DropdownMenu(
                    expanded = layerMenuExpanded,
                    onDismissRequest = { layerMenuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("置于顶层") },
                        leadingIcon = { Icon(Icons.Filled.VerticalAlignTop, null) },
                        onClick = {
                            layerMenuExpanded = false
                            onLayerMove(ElementLayerMove.ToFront)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("上移一层") },
                        leadingIcon = { Icon(Icons.Filled.ArrowUpward, null) },
                        onClick = {
                            layerMenuExpanded = false
                            onLayerMove(ElementLayerMove.Forward)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("下移一层") },
                        leadingIcon = { Icon(Icons.Filled.ArrowDownward, null) },
                        onClick = {
                            layerMenuExpanded = false
                            onLayerMove(ElementLayerMove.Backward)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("置于底层") },
                        leadingIcon = { Icon(Icons.Filled.VerticalAlignBottom, null) },
                        onClick = {
                            layerMenuExpanded = false
                            onLayerMove(ElementLayerMove.ToBack)
                        }
                    )
                }
            }
            HorizontalDivider(Modifier.height(24.dp).width(1.dp))
            FilledTonalButton(onClick = onRewrite) { Text("改写") }
            FilledTonalButton(onClick = onAsk) { Text("提问") }
            FilledTonalButton(onClick = onImageSearch) { Text("图片搜索") }
        }
    }
}

@Composable
private fun NavigationPanel(
    panel: String,
    document: DocumentV2,
    activePage: Int,
    onSelectPage: (Int) -> Unit,
    onDocumentChanged: (DocumentV2) -> Unit,
    onDismiss: () -> Unit
) {
    var search by remember { mutableStateOf("") }
    // P3: 已移除内部 Surface，由 ModalBottomSheet 提供容器
    Column(Modifier.fillMaxWidth().padding(16.dp).widthIn(min = 320.dp, max = 620.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(when(panel) { "pages" -> "页面"; "search" -> "全文搜索"; "settings" -> "页面设置"; else -> "笔记" }, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, "关闭") }
        }
        when (panel) {
            "add" -> {
                Button(onClick = { onDocumentChanged(document.copy(pages = document.pages + PageV2())); onDismiss() }) { Text("新增页面") }
            }
            "pages" -> document.pages.forEachIndexed { index, page ->
                FilledTonalButton(onClick = { onSelectPage(index) }, modifier = Modifier.fillMaxWidth()) {
                    Text("第 ${index + 1} 页 · ${page.elements.size} 个元素", Modifier.weight(1f))
                    if (index == activePage) Icon(Icons.Filled.Check, null)
                }
            }
            "search" -> {
                TextField(search, { search = it }, Modifier.fillMaxWidth(), placeholder = { Text("搜索所有文本和识别墨迹") })
                document.pages.forEachIndexed { index, page ->
                    val text = page.elements.map { it.semanticText }.joinToString(" ")
                    if (search.isNotBlank() && text.contains(search, true)) FilledTonalButton(
                        onClick = { onSelectPage(index) }, modifier = Modifier.fillMaxWidth()
                    ) { Text("第 ${index + 1} 页：${text.take(80)}") }
                }
            }
            "settings" -> {
                Text("当前页面背景")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("blank" to "空白", "grid" to "方格", "rule" to "横线").forEach { (value, label) ->
                        FilterChip(document.pages[activePage].background == value, {
                            onDocumentChanged(document.copy(pages = document.pages.mapIndexed { index, page -> if (index == activePage) page.copy(background = value) else page }))
                        }, label = { Text(label) })
                    }
                }
            }
            else -> Text("更多页面操作将在这里显示。")
        }
    }
}

@Composable
private fun AiPanel(
    wide: Boolean,
    status: String?,
    answer: String,
    snapshot: MarkdownSnapshot?,
    question: String,
    onQuestion: (String) -> Unit,
    onSubmit: () -> Unit,
    onWhiteboard: () -> Unit,
    onDismiss: () -> Unit,
    onInsertText: () -> Unit,
    onInsertInk: () -> Unit
) {
    val answerScroll = rememberScrollState()
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    val answerMaxHeight = screenHeight * if (wide) .64f else .42f
    LaunchedEffect(answer.length, snapshot?.blocks?.lastOrNull()?.revision) {
        if ((answer.isNotBlank() || !snapshot?.blocks.isNullOrEmpty()) && !answerScroll.isScrollInProgress) {
            // Wait for the newly parsed Markdown block to update the scroll range.
            kotlinx.coroutines.yield()
            answerScroll.scrollTo(answerScroll.maxValue)
        }
    }
    // P4: 宽屏用 Surface 侧栏；窄屏由 ModalBottomSheet 提供容器，不再包 Surface
    val content: @Composable () -> Unit = {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("AI 助手", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, "关闭") }
            }
            TextField(
                value = question,
                onValueChange = onQuestion,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("基于笔记提问") },
                singleLine = true,
                trailingIcon = {
                    IconButton(onClick = onSubmit, enabled = question.isNotBlank()) {
                        Icon(Icons.Filled.ArrowUpward, contentDescription = "发送")
                    }
                }
            )
            OutlinedButton(
                onClick = onWhiteboard,
                enabled = question.isNotBlank() && status == null,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.Draw, contentDescription = null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("白板讲解（把概念画到画布上）")
            }
            // P1: 思考 → 回答 状态用 Crossfade 平滑过渡
            val aiState = when {
                status == "思考" && snapshot?.blocks.isNullOrEmpty() -> "thinking"
                answer.isNotBlank() || !snapshot?.blocks.isNullOrEmpty() -> "answer"
                status == "回答" -> "streaming"
                else -> "idle"
            }
            Crossfade(targetState = aiState, animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>(), label = "aiState") { state ->
                when (state) {
                    "thinking" -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        LoadingIndicator(Modifier.size(36.dp))
                    }
                    "streaming" -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    "answer" -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            Modifier.fillMaxWidth()
                                .heightIn(min = 72.dp, max = answerMaxHeight)
                                .verticalScroll(answerScroll)
                        ) {
                            if (snapshot != null) {
                                StreamingMarkdownContent(
                                    snapshot = snapshot,
                                    modifier = Modifier.fillMaxWidth().padding(end = 8.dp),
                                )
                            } else {
                                StreamingMarkdownContent(
                                    markdown = answer,
                                    streaming = status == "回答",
                                    modifier = Modifier.fillMaxWidth().padding(end = 8.dp),
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = onInsertText) { Text("插入标准字体") }
                            FilledTonalButton(onClick = onInsertInk) { Text("插入个人笔迹") }
                        }
                    }
                    else -> Spacer(Modifier.height(4.dp))
                }
            }
        }
    }
    if (wide) {
        Surface(
            modifier = Modifier.fillMaxHeight().width(380.dp).padding(12.dp),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 0.dp, shadowElevation = 0.dp
        ) { content() }
    } else {
        content()
    }
}

private fun selectionBounds(elements: List<CanvasElement>): UFrame? {
    if (elements.isEmpty()) return null
    val left = elements.minOf { it.frame.left }; val top = elements.minOf { it.frame.top }
    val right = elements.maxOf { it.frame.right }; val bottom = elements.maxOf { it.frame.bottom }
    return UFrame(left, top, right - left, bottom - top)
}

private fun markdownTextFrame(base: UFrame, markdown: String, fontSize: Float): UFrame {
    val charactersPerLine = (base.width / (fontSize.coerceAtLeast(10f) * .62f)).toInt().coerceAtLeast(12)
    var visualLines = 0f
    markdown.lines().forEach { rawLine ->
        val line = rawLine
            .replace(Regex("^\\s{0,3}#{1,6}\\s+"), "")
            .replace(Regex("^\\s*(?:[-+*]|\\d+[.)])\\s+"), "")
            .replace(Regex("[*_`~]"), "")
        val wraps = kotlin.math.ceil(line.length.coerceAtLeast(1).toDouble() / charactersPerLine).toFloat()
        visualLines += wraps * if (rawLine.trimStart().startsWith('#')) 1.35f else 1f
        if (rawLine.isBlank()) visualLines += .45f
    }
    val estimatedHeight = visualLines * fontSize.coerceAtLeast(12f) * 1.55f + 28f
    return base.copy(height = estimatedHeight.coerceIn(base.height, 900f))
}

private fun cloneElement(element: CanvasElement, frame: UFrame): CanvasElement = when (element) {
    is InkElement -> element.copy(id = uid(), frame = frame)
    is TextElement -> element.copy(id = uid(), frame = frame)
    is TableElement -> element.copy(id = uid(), frame = frame)
    is FormulaElement -> element.copy(id = uid(), frame = frame)
    is PlotElement -> element.copy(id = uid(), frame = frame)
    is ImageElement -> element.copy(id = uid(), frame = frame)
    is ImageCarouselElement -> element.copy(id = uid(), frame = frame)
    is ShapeElement -> element.copy(id = uid(), frame = frame)
    is StickyNoteElement -> element.copy(id = uid(), frame = frame)
    is StickerElement -> element.copy(id = uid(), frame = frame)
    is MaskingTapeElement -> element.copy(id = uid(), frame = frame)
    is AttachmentElement -> element.copy(id = uid(), frame = frame)
    is AudioMarkerElement -> element.copy(id = uid(), frame = frame)
}

private fun aiTextAsInk(context: android.content.Context, pageId: String, text: String, top: Float, color: Long): InkElement {
    val pressure = runCatching {
        val raw = context.getSharedPreferences("handwriting_profile", android.content.Context.MODE_PRIVATE).getString("samples", null)
        val root = org.json.JSONObject(raw ?: "{}")
        var total = 0.0; var count = 0
        root.keys().forEach { key ->
            val strokes = root.optJSONArray(key) ?: return@forEach
            for (i in 0 until strokes.length()) {
                val points = strokes.optJSONArray(i) ?: continue
                for (j in 0 until points.length()) { total += points.optJSONObject(j)?.optDouble("pressure", .55) ?: .55; count++ }
            }
        }
        if (count == 0) .55f else (total / count).toFloat()
    }.getOrDefault(.55f)
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 42f; typeface = android.graphics.Typeface.create("sans-serif-light", android.graphics.Typeface.NORMAL)
    }
    val paths = mutableListOf<List<UPoint>>()
    var baseline = 48f
    text.lines().flatMap { it.chunked(22) }.take(60).forEach { line ->
        val glyph = android.graphics.Path(); paint.getTextPath(line, 0, line.length, 0f, baseline, glyph)
        val measure = android.graphics.PathMeasure(glyph, false)
        do {
            val points = mutableListOf<UPoint>(); val pos = FloatArray(2); var distance = 0f
            while (distance <= measure.length) {
                if (measure.getPosTan(distance, pos, null)) points += UPoint(pos[0], pos[1], pressure, System.currentTimeMillis() + points.size)
                distance += 3.5f
            }
            if (points.size > 1) paths += points
        } while (measure.nextContour())
        baseline += 62f
    }
    val width = paths.flatten().maxOfOrNull { it.x }?.coerceAtLeast(280f) ?: 280f
    val height = paths.flatten().maxOfOrNull { it.y }?.coerceAtLeast(80f) ?: 80f
    return InkElement(pageId = pageId, frame = UFrame(80f, top, width, height), strokes = paths, color = color, aiGenerated = true, recognizedText = text)
}
