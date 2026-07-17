package com.feng.suixinji.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.VerticalAlignBottom
import androidx.compose.material.icons.filled.VerticalAlignTop
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Notewise-style transform chrome for one selected sticker.
 *
 * The root deliberately has no pointer input. Only the selected sticker, visible handles, crop
 * window, and Material toolbar consume gestures, so the rest of the notebook canvas remains live.
 * [scale] converts page coordinates to the overlay's pixels.
 */
@Composable
fun StickerTransformOverlay(
    selected: CanvasElement,
    scale: Float,
    cropMode: Boolean,
    cropDraft: NormalizedCropRect,
    cropEnabled: Boolean = true,
    // 文本/表格等内容可交互的元素：移动热区只保留四边条带，中心镂空，
    // 点击可穿透到内容本身（编辑文字、填写单元格）
    contentInteractive: Boolean = false,
    // DIY 抠图贴纸：工具条追加风格化菜单（原图/漫画/像素/素描）
    styleEnabled: Boolean = false,
    onApplyStyle: (String) -> Unit = {},
    // 预览/提交总是同时携带 frame 与 rotation：任何一次提交都包含两个维度的
    // 当前值，杜绝“缩放提交抹掉旋转、旋转提交还原尺寸”的相互覆盖。
    onTransformPreview: (UFrame, Float) -> Unit,
    onTransformCommit: (UFrame, Float) -> Unit,
    onDelete: () -> Unit,
    onLayerMove: (ElementLayerMove) -> Unit,
    onEnterCrop: () -> Unit,
    onCropDraft: (NormalizedCropRect) -> Unit,
    onCropConfirm: () -> Unit,
    onCropCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val safeScale = scale.coerceAtLeast(0.001f)
    val density = LocalDensity.current
    val primary = MaterialTheme.colorScheme.primary
    val error = MaterialTheme.colorScheme.error
    val surface = MaterialTheme.colorScheme.surfaceContainerHigh

    var visualFrame by remember(selected.id) { mutableStateOf(selected.frame) }
    var visualRotation by remember(selected.id) { mutableStateOf(selected.rotation) }
    var visualCrop by remember(selected.id) { mutableStateOf(cropDraft.sanitized()) }
    var frameGestureActive by remember(selected.id) { mutableStateOf(false) }
    var rotationGestureActive by remember(selected.id) { mutableStateOf(false) }
    var cropGestureActive by remember(selected.id) { mutableStateOf(false) }

    LaunchedEffect(selected.frame, frameGestureActive) {
        if (!frameGestureActive) visualFrame = selected.frame
    }
    LaunchedEffect(selected.rotation, rotationGestureActive) {
        if (!rotationGestureActive) visualRotation = selected.rotation
    }
    LaunchedEffect(cropDraft, cropGestureActive) {
        if (!cropGestureActive) visualCrop = cropDraft.sanitized()
    }

    val currentFrame by rememberUpdatedState(visualFrame)
    val currentRotation by rememberUpdatedState(visualRotation)
    val currentCrop by rememberUpdatedState(visualCrop)
    // 移动/裁切热区的 pointerInput 协程不随重组重启，必须经 State 读取最新回调，
    // 否则风格化等外部变更后，拖动提交会用旧闭包里的过期元素快照整体回写
    val currentOnTransformPreview = rememberUpdatedState(onTransformPreview)
    val currentOnTransformCommit = rememberUpdatedState(onTransformCommit)
    val currentOnCropDraft = rememberUpdatedState(onCropDraft)

    fun pxToDp(value: Float): Dp = with(density) { value.toDp() }
    fun pageToDp(value: Float): Dp = pxToDp(value * safeScale)

    val frameLeft = pageToDp(visualFrame.left)
    val frameTop = pageToDp(visualFrame.top)
    val frameWidth = pageToDp(visualFrame.width)
    val frameHeight = pageToDp(visualFrame.height)
    val hitTarget = 36.dp
    val hitTargetPx = with(density) { hitTarget.toPx() }
    val rotationGapPx = with(density) { 42.dp.toPx() }
    val toolbarGapPx = with(density) { 56.dp.toPx() }
    val toolbarWidth = if (cropMode) 156.dp else {
        (if (cropEnabled) 152.dp else 104.dp) + (if (styleEnabled) 48.dp else 0.dp)
    }
    val toolbarWidthPx = with(density) { toolbarWidth.toPx() }

    val cropFrame = visualCrop.toPageFrame(visualFrame)
    val frameCenter = UPoint(visualFrame.centerX, visualFrame.centerY)
    val rotatedCropCenter = rotatePoint(
        UPoint(cropFrame.centerX, cropFrame.centerY),
        frameCenter,
        visualRotation
    )
    val rotatedFrameCorners = ResizeCorner.entries.map {
        rotatePoint(it.point(visualFrame), frameCenter, visualRotation)
    }
    val rotatedLeft = rotatedFrameCorners.minOf { it.x }
    val rotatedRight = rotatedFrameCorners.maxOf { it.x }
    val rotatedTop = rotatedFrameCorners.minOf { it.y }

    Box(modifier.fillMaxSize().zIndex(80f)) {
        // Drawing-only layer: it never participates in hit testing.
        Canvas(Modifier.fillMaxSize().zIndex(0f)) {
            val left = visualFrame.left * safeScale
            val top = visualFrame.top * safeScale
            val right = visualFrame.right * safeScale
            val bottom = visualFrame.bottom * safeScale
            val centerX = visualFrame.centerX * safeScale
            val centerY = visualFrame.centerY * safeScale
            val strokeWidth = 2.dp.toPx()

            rotate(visualRotation, Offset(centerX, centerY)) {
                drawRect(
                    color = primary,
                    topLeft = Offset(left, top),
                    size = Size((right - left).coerceAtLeast(1f), (bottom - top).coerceAtLeast(1f)),
                    style = Stroke(strokeWidth)
                )

                if (cropMode) {
                    val cropLeft = cropFrame.left * safeScale
                    val cropTop = cropFrame.top * safeScale
                    val cropRight = cropFrame.right * safeScale
                    val cropBottom = cropFrame.bottom * safeScale
                    val shade = Color.Black.copy(alpha = 0.46f)

                    drawRect(shade, Offset(left, top), Size(right - left, (cropTop - top).coerceAtLeast(0f)))
                    drawRect(shade, Offset(left, cropBottom), Size(right - left, (bottom - cropBottom).coerceAtLeast(0f)))
                    drawRect(shade, Offset(left, cropTop), Size((cropLeft - left).coerceAtLeast(0f), cropBottom - cropTop))
                    drawRect(shade, Offset(cropRight, cropTop), Size((right - cropRight).coerceAtLeast(0f), cropBottom - cropTop))
                    drawRect(
                        color = Color.White,
                        topLeft = Offset(cropLeft, cropTop),
                        size = Size(cropRight - cropLeft, cropBottom - cropTop),
                        style = Stroke(3.dp.toPx())
                    )
                    drawRect(
                        color = primary,
                        topLeft = Offset(cropLeft, cropTop),
                        size = Size(cropRight - cropLeft, cropBottom - cropTop),
                        style = Stroke(1.5.dp.toPx())
                    )
                    for (division in 1..2) {
                        val fraction = division / 3f
                        drawLine(
                            Color.White.copy(alpha = .72f),
                            Offset(cropLeft + (cropRight - cropLeft) * fraction, cropTop),
                            Offset(cropLeft + (cropRight - cropLeft) * fraction, cropBottom),
                            1.dp.toPx()
                        )
                        drawLine(
                            Color.White.copy(alpha = .72f),
                            Offset(cropLeft, cropTop + (cropBottom - cropTop) * fraction),
                            Offset(cropRight, cropTop + (cropBottom - cropTop) * fraction),
                            1.dp.toPx()
                        )
                    }
                } else {
                    drawLine(
                        color = primary,
                        start = Offset(centerX, bottom),
                        end = Offset(centerX, bottom + rotationGapPx - hitTargetPx * 0.28f),
                        strokeWidth = strokeWidth
                    )
                }
            }
        }

        if (!cropMode) {
            // Dragging the selected object's visible frame moves it.
            val moveDragInput = Modifier.pointerInput(selected.id, safeScale) {
                var working = currentFrame
                detectDragGestures(
                    onDragStart = {
                        frameGestureActive = true
                        working = currentFrame
                    },
                    onDragCancel = {
                        frameGestureActive = false
                        currentOnTransformCommit.value(working, currentRotation)
                    },
                    onDragEnd = {
                        frameGestureActive = false
                        currentOnTransformCommit.value(working, currentRotation)
                    },
                    onDrag = { change, amount ->
                        change.consume()
                        working = working.translated(amount.x / safeScale, amount.y / safeScale)
                        visualFrame = working
                        currentOnTransformPreview.value(working, currentRotation)
                    }
                )
            }
            Box(
                Modifier
                    .offset(frameLeft, frameTop)
                    .size(frameWidth, frameHeight)
                    .graphicsLayer { rotationZ = visualRotation }
                    .zIndex(1f)
            ) {
                if (contentInteractive) {
                    // 四边条带拖动移动；中心镂空，点击穿透到内容
                    val edge = 26.dp
                    Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(edge).then(moveDragInput))
                    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(edge).then(moveDragInput))
                    Box(Modifier.align(Alignment.CenterStart).fillMaxHeight().width(edge).then(moveDragInput))
                    Box(Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(edge).then(moveDragInput))
                } else {
                    Box(Modifier.fillMaxSize().then(moveDragInput))
                }
            }

            ResizeCorner.entries.forEach { corner ->
                val center = rotatePoint(corner.point(visualFrame), frameCenter, visualRotation)
                StickerHandle(
                    centerX = center.x * safeScale,
                    centerY = center.y * safeScale,
                    hitTarget = hitTarget,
                    density = density,
                    color = primary,
                    modifier = Modifier.zIndex(4f),
                    onDragStart = {
                        frameGestureActive = true
                        currentFrame
                    },
                    onDrag = { start, deltaX, deltaY ->
                        val localDelta = rotateVector(deltaX / safeScale, deltaY / safeScale, -visualRotation)
                        val resized = resizeFromCorner(start, corner, localDelta.x, localDelta.y, currentRotation)
                        visualFrame = resized
                        onTransformPreview(resized, currentRotation)
                    },
                    onDragFinished = { start, deltaX, deltaY ->
                        val localDelta = rotateVector(deltaX / safeScale, deltaY / safeScale, -visualRotation)
                        val resized = resizeFromCorner(start, corner, localDelta.x, localDelta.y, currentRotation)
                        visualFrame = resized
                        frameGestureActive = false
                        onTransformCommit(resized, currentRotation)
                    }
                )
            }

            val rotationPoint = rotatePoint(
                UPoint(visualFrame.centerX, visualFrame.bottom + rotationGapPx / safeScale),
                frameCenter,
                visualRotation
            )
            val rotationCenterX = rotationPoint.x * safeScale
            val rotationCenterY = rotationPoint.y * safeScale
            RotationHandle(
                centerX = rotationCenterX,
                centerY = rotationCenterY,
                hitTarget = hitTarget,
                density = density,
                color = primary,
                modifier = Modifier.zIndex(5f),
                onDragStart = {
                    rotationGestureActive = true
                    // 起点在手势开始时按当前状态实时计算，不用组合期的旧快照
                    val frame = currentFrame
                    RotationStart(
                        frame = frame,
                        rotation = currentRotation,
                        pointer = rotatePoint(
                            UPoint(frame.centerX, frame.bottom + rotationGapPx / safeScale),
                            UPoint(frame.centerX, frame.centerY),
                            currentRotation
                        )
                    )
                },
                onDrag = { start, deltaX, deltaY ->
                    val value = rotationFor(start, deltaX / safeScale, deltaY / safeScale)
                    visualRotation = value
                    onTransformPreview(currentFrame, value)
                },
                onDragFinished = { start, deltaX, deltaY ->
                    val value = rotationFor(start, deltaX / safeScale, deltaY / safeScale)
                    visualRotation = value
                    rotationGestureActive = false
                    onTransformCommit(currentFrame, value)
                }
            )
        } else {
            // The crop window itself can be repositioned without moving the sticker.
            Box(
                Modifier
                    .offset(
                        pageToDp(rotatedCropCenter.x - cropFrame.width / 2f),
                        pageToDp(rotatedCropCenter.y - cropFrame.height / 2f)
                    )
                    .size(pageToDp(cropFrame.width), pageToDp(cropFrame.height))
                    .graphicsLayer { rotationZ = visualRotation }
                    .zIndex(2f)
                    .pointerInput(selected.id, safeScale, "crop-move") {
                        var working = currentCrop
                        detectDragGestures(
                            onDragStart = {
                                cropGestureActive = true
                                working = currentCrop
                            },
                            onDragCancel = {
                                cropGestureActive = false
                                visualCrop = working
                                currentOnCropDraft.value(working)
                            },
                            onDragEnd = {
                                cropGestureActive = false
                                visualCrop = working
                                currentOnCropDraft.value(working)
                            },
                            onDrag = { change, amount ->
                                change.consume()
                                val localDelta = rotateVector(
                                    amount.x / safeScale,
                                    amount.y / safeScale,
                                    -visualRotation
                                )
                                working = working.moved(
                                    dx = localDelta.x / visualFrame.width.coerceAtLeast(1f),
                                    dy = localDelta.y / visualFrame.height.coerceAtLeast(1f)
                                )
                                visualCrop = working
                                currentOnCropDraft.value(working)
                            }
                        )
                    }
            )

            ResizeCorner.entries.forEach { corner ->
                val center = rotatePoint(corner.point(cropFrame), frameCenter, visualRotation)
                CropHandle(
                    centerX = center.x * safeScale,
                    centerY = center.y * safeScale,
                    hitTarget = hitTarget,
                    density = density,
                    color = primary,
                    modifier = Modifier.zIndex(5f),
                    onDragStart = {
                        cropGestureActive = true
                        CropStart(currentCrop, visualFrame, corner)
                    },
                    onDrag = { start, deltaX, deltaY ->
                        val localDelta = rotateVector(deltaX / safeScale, deltaY / safeScale, -visualRotation)
                        val next = cropFromCorner(start, localDelta.x, localDelta.y)
                        visualCrop = next
                        onCropDraft(next)
                    },
                    onDragFinished = { start, deltaX, deltaY ->
                        val localDelta = rotateVector(deltaX / safeScale, deltaY / safeScale, -visualRotation)
                        val next = cropFromCorner(start, localDelta.x, localDelta.y)
                        visualCrop = next
                        cropGestureActive = false
                        onCropDraft(next)
                    }
                )
            }

            CropEdge.entries.forEach { edge ->
                val center = rotatePoint(edge.point(cropFrame), frameCenter, visualRotation)
                DragHandle(
                    centerX = center.x * safeScale,
                    centerY = center.y * safeScale,
                    hitTarget = hitTarget,
                    density = density,
                    modifier = Modifier.zIndex(5f),
                    onDragStart = {
                        cropGestureActive = true
                        CropEdgeStart(currentCrop, visualFrame, edge)
                    },
                    onDrag = { start, deltaX, deltaY ->
                        val localDelta = rotateVector(deltaX / safeScale, deltaY / safeScale, -visualRotation)
                        val next = cropFromEdge(start, localDelta.x, localDelta.y)
                        visualCrop = next
                        onCropDraft(next)
                    },
                    onDragFinished = { start, deltaX, deltaY ->
                        val localDelta = rotateVector(deltaX / safeScale, deltaY / safeScale, -visualRotation)
                        val next = cropFromEdge(start, localDelta.x, localDelta.y)
                        visualCrop = next
                        cropGestureActive = false
                        onCropDraft(next)
                    }
                ) {
                    Surface(
                        modifier = if (edge == CropEdge.Top || edge == CropEdge.Bottom) {
                            Modifier.size(width = 24.dp, height = 8.dp)
                        } else Modifier.size(width = 8.dp, height = 24.dp),
                        shape = CircleShape,
                        color = Color.White,
                        border = BorderStroke(2.dp, primary),
                        shadowElevation = 2.dp
                    ) {}
                }
            }
        }

        // Toolbar is positioned relative to the selection, but stays upright while the sticker rotates.
        Box(
            Modifier
                .offset(
                    x = pxToDp(((rotatedLeft + rotatedRight) / 2f) * safeScale - toolbarWidthPx / 2f),
                    y = pxToDp((rotatedTop * safeScale - toolbarGapPx).coerceAtLeast(with(density) { 4.dp.toPx() }))
                )
                .size(toolbarWidth, 52.dp)
                .zIndex(8f),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                color = surface,
                shape = RoundedCornerShape(22.dp),
                shadowElevation = 5.dp,
                tonalElevation = 3.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (cropMode) {
                        IconButton(onClick = onCropCancel) {
                            Icon(Icons.Filled.Close, contentDescription = "取消裁切")
                        }
                        IconButton(onClick = {
                            val full = NormalizedCropRect.Full
                            visualCrop = full
                            onCropDraft(full)
                        }) {
                            Icon(Icons.Filled.Refresh, contentDescription = "重置裁切")
                        }
                        IconButton(onClick = onCropConfirm) {
                            Icon(Icons.Filled.Check, contentDescription = "完成裁切", tint = primary)
                        }
                    } else {
                        if (cropEnabled) {
                            IconButton(onClick = onEnterCrop) {
                                Icon(Icons.Filled.Crop, contentDescription = "裁切")
                            }
                        }
                        if (styleEnabled) {
                            Box {
                                var styleMenu by remember { mutableStateOf(false) }
                                IconButton(onClick = { styleMenu = true }) {
                                    Icon(Icons.Filled.AutoFixHigh, contentDescription = "风格化")
                                }
                                DropdownMenu(
                                    expanded = styleMenu,
                                    onDismissRequest = { styleMenu = false }
                                ) {
                                    listOf(
                                        "original" to "原图",
                                        "comic" to "漫画风",
                                        "pixel" to "像素风",
                                        "sketch" to "素描风"
                                    ).forEach { (value, label) ->
                                        DropdownMenuItem(
                                            text = { Text(label) },
                                            onClick = { styleMenu = false; onApplyStyle(value) }
                                        )
                                    }
                                }
                            }
                        }
                        Box {
                            var layerMenu by remember { mutableStateOf(false) }
                            IconButton(onClick = { layerMenu = true }) {
                                Icon(Icons.Filled.Layers, contentDescription = "图层")
                            }
                            DropdownMenu(
                                expanded = layerMenu,
                                onDismissRequest = { layerMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("置于顶层") },
                                    leadingIcon = { Icon(Icons.Filled.VerticalAlignTop, null) },
                                    onClick = {
                                        layerMenu = false
                                        onLayerMove(ElementLayerMove.ToFront)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("上移一层") },
                                    leadingIcon = { Icon(Icons.Filled.ArrowUpward, null) },
                                    onClick = {
                                        layerMenu = false
                                        onLayerMove(ElementLayerMove.Forward)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("下移一层") },
                                    leadingIcon = { Icon(Icons.Filled.ArrowDownward, null) },
                                    onClick = {
                                        layerMenu = false
                                        onLayerMove(ElementLayerMove.Backward)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("置于底层") },
                                    leadingIcon = { Icon(Icons.Filled.VerticalAlignBottom, null) },
                                    onClick = {
                                        layerMenu = false
                                        onLayerMove(ElementLayerMove.ToBack)
                                    }
                                )
                            }
                        }
                        IconButton(onClick = onDelete) {
                            Icon(Icons.Filled.Delete, contentDescription = "删除贴纸", tint = error)
                        }
                    }
                }
            }
        }
    }
}

private enum class ResizeCorner {
    TopLeft,
    TopRight,
    BottomRight,
    BottomLeft;

    fun point(frame: UFrame): UPoint = when (this) {
        TopLeft -> UPoint(frame.left, frame.top)
        TopRight -> UPoint(frame.right, frame.top)
        BottomRight -> UPoint(frame.right, frame.bottom)
        BottomLeft -> UPoint(frame.left, frame.bottom)
    }
}

private enum class CropEdge {
    Top,
    Right,
    Bottom,
    Left;

    fun point(frame: UFrame): UPoint = when (this) {
        Top -> UPoint(frame.centerX, frame.top)
        Right -> UPoint(frame.right, frame.centerY)
        Bottom -> UPoint(frame.centerX, frame.bottom)
        Left -> UPoint(frame.left, frame.centerY)
    }
}

@Composable
private fun StickerHandle(
    centerX: Float,
    centerY: Float,
    hitTarget: Dp,
    density: androidx.compose.ui.unit.Density,
    color: Color,
    modifier: Modifier,
    onDragStart: () -> UFrame,
    onDrag: (UFrame, Float, Float) -> Unit,
    onDragFinished: (UFrame, Float, Float) -> Unit
) {
    DragHandle(
        centerX = centerX,
        centerY = centerY,
        hitTarget = hitTarget,
        density = density,
        modifier = modifier,
        onDragStart = onDragStart,
        onDrag = onDrag,
        onDragFinished = onDragFinished
    ) {
        Surface(
            modifier = Modifier.size(16.dp),
            shape = CircleShape,
            color = Color.White,
            border = BorderStroke(2.dp, color),
            shadowElevation = 2.dp
        ) {}
    }
}

@Composable
private fun CropHandle(
    centerX: Float,
    centerY: Float,
    hitTarget: Dp,
    density: androidx.compose.ui.unit.Density,
    color: Color,
    modifier: Modifier,
    onDragStart: () -> CropStart,
    onDrag: (CropStart, Float, Float) -> Unit,
    onDragFinished: (CropStart, Float, Float) -> Unit
) {
    DragHandle(
        centerX = centerX,
        centerY = centerY,
        hitTarget = hitTarget,
        density = density,
        modifier = modifier,
        onDragStart = onDragStart,
        onDrag = onDrag,
        onDragFinished = onDragFinished
    ) {
        Surface(
            modifier = Modifier.size(18.dp),
            shape = RoundedCornerShape(4.dp),
            color = Color.White,
            border = BorderStroke(2.dp, color),
            shadowElevation = 2.dp
        ) {}
    }
}

@Composable
private fun RotationHandle(
    centerX: Float,
    centerY: Float,
    hitTarget: Dp,
    density: androidx.compose.ui.unit.Density,
    color: Color,
    modifier: Modifier,
    onDragStart: () -> RotationStart,
    onDrag: (RotationStart, Float, Float) -> Unit,
    onDragFinished: (RotationStart, Float, Float) -> Unit
) {
    DragHandle(
        centerX = centerX,
        centerY = centerY,
        hitTarget = hitTarget,
        density = density,
        modifier = modifier,
        onDragStart = onDragStart,
        onDrag = onDrag,
        onDragFinished = onDragFinished
    ) {
        Surface(
            modifier = Modifier.size(30.dp),
            shape = CircleShape,
            color = Color.White,
            border = BorderStroke(2.dp, color),
            shadowElevation = 3.dp
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Filled.RotateRight,
                    contentDescription = "旋转贴纸",
                    modifier = Modifier.size(18.dp),
                    tint = color
                )
            }
        }
    }
}

@Composable
private fun <T> DragHandle(
    centerX: Float,
    centerY: Float,
    hitTarget: Dp,
    density: androidx.compose.ui.unit.Density,
    modifier: Modifier,
    onDragStart: () -> T,
    onDrag: (T, Float, Float) -> Unit,
    onDragFinished: (T, Float, Float) -> Unit,
    content: @Composable () -> Unit
) {
    val hitPx = with(density) { hitTarget.toPx() }
    val left = with(density) { (centerX - hitPx / 2f).toDp() }
    val top = with(density) { (centerY - hitPx / 2f).toDp() }
    // 指针协程用稳定 key 保活（预览重组不打断手势），但这意味着协程闭包
    // 可能长期持有旧的回调实例。必须经 State 间接读取最新回调，否则提交
    // 会用首次组合捕获的过期贴纸快照回写，把另一维度的变换（旋转/尺寸）覆盖掉。
    val currentOnDragStart = rememberUpdatedState(onDragStart)
    val currentOnDrag = rememberUpdatedState(onDrag)
    val currentOnDragFinished = rememberUpdatedState(onDragFinished)
    Box(
        modifier
            .offset(left, top)
            .size(hitTarget)
            .pointerInput(Unit) {
                var start: T? = null
                var totalX = 0f
                var totalY = 0f
                detectDragGestures(
                    onDragStart = {
                        start = currentOnDragStart.value()
                        totalX = 0f
                        totalY = 0f
                    },
                    onDragCancel = {
                        start?.let { currentOnDragFinished.value(it, totalX, totalY) }
                        start = null
                    },
                    onDragEnd = {
                        start?.let { currentOnDragFinished.value(it, totalX, totalY) }
                        start = null
                    },
                    onDrag = { change, amount ->
                        change.consume()
                        totalX += amount.x
                        totalY += amount.y
                        start?.let { currentOnDrag.value(it, totalX, totalY) }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

private data class RotationStart(
    val frame: UFrame,
    val rotation: Float,
    val pointer: UPoint
)

private data class CropStart(
    val crop: NormalizedCropRect,
    val frame: UFrame,
    val corner: ResizeCorner
)

private data class CropEdgeStart(
    val crop: NormalizedCropRect,
    val frame: UFrame,
    val edge: CropEdge
)

private fun resizeFromCorner(
    start: UFrame,
    corner: ResizeCorner,
    deltaX: Float,
    deltaY: Float,
    rotationDegrees: Float = 0f
): UFrame {
    val signedWidth = when (corner) {
        ResizeCorner.TopLeft, ResizeCorner.BottomLeft -> start.width - deltaX
        ResizeCorner.TopRight, ResizeCorner.BottomRight -> start.width + deltaX
    }
    val signedHeight = when (corner) {
        ResizeCorner.TopLeft, ResizeCorner.TopRight -> start.height - deltaY
        ResizeCorner.BottomLeft, ResizeCorner.BottomRight -> start.height + deltaY
    }

    // Project the dragged diagonal onto the original diagonal. This preserves aspect ratio while
    // still responding naturally when the user mostly moves along just one axis.
    val denominator = start.width * start.width + start.height * start.height
    val projectedScale = if (denominator <= 0.001f) 1f else {
        (signedWidth * start.width + signedHeight * start.height) / denominator
    }
    val minimumScale = max(48f / start.width.coerceAtLeast(1f), 48f / start.height.coerceAtLeast(1f))
    val factor = projectedScale.coerceAtLeast(minimumScale)
    val width = start.width * factor
    val height = start.height * factor

    // 锚定“拖拽角的视觉对角”：贴纸绕中心旋转渲染，锚点必须在旋转后的
    // 屏幕坐标里保持不动，否则旋转贴纸缩放时会整体漂移。
    val anchorLocalX = when (corner) {
        ResizeCorner.TopLeft, ResizeCorner.BottomLeft -> start.width / 2f
        ResizeCorner.TopRight, ResizeCorner.BottomRight -> -start.width / 2f
    }
    val anchorLocalY = when (corner) {
        ResizeCorner.TopLeft, ResizeCorner.TopRight -> start.height / 2f
        ResizeCorner.BottomLeft, ResizeCorner.BottomRight -> -start.height / 2f
    }
    val anchorOffset = rotateVector(anchorLocalX, anchorLocalY, rotationDegrees)
    val anchorX = start.centerX + anchorOffset.x
    val anchorY = start.centerY + anchorOffset.y
    val newOffset = rotateVector(anchorLocalX * factor, anchorLocalY * factor, rotationDegrees)
    val centerX = anchorX - newOffset.x
    val centerY = anchorY - newOffset.y
    return UFrame(centerX - width / 2f, centerY - height / 2f, width, height)
}

private fun rotationFor(start: RotationStart, deltaX: Float, deltaY: Float): Float {
    val centerX = start.frame.centerX
    val centerY = start.frame.centerY
    val startAngle = atan2(start.pointer.y - centerY, start.pointer.x - centerX)
    val endAngle = atan2(
        start.pointer.y + deltaY - centerY,
        start.pointer.x + deltaX - centerX
    )
    val degrees = start.rotation + (endAngle - startAngle) * 180f / PI.toFloat()
    return ((degrees + 540f) % 360f) - 180f
}

private fun NormalizedCropRect.toPageFrame(frame: UFrame): UFrame = UFrame(
    left = frame.left + left * frame.width,
    top = frame.top + top * frame.height,
    width = width * frame.width,
    height = height * frame.height
)

private fun NormalizedCropRect.moved(dx: Float, dy: Float): NormalizedCropRect {
    val safe = sanitized()
    val left = (safe.left + dx).coerceIn(0f, 1f - safe.width)
    val top = (safe.top + dy).coerceIn(0f, 1f - safe.height)
    return NormalizedCropRect(left, top, left + safe.width, top + safe.height).sanitized()
}

private fun cropFromCorner(start: CropStart, deltaX: Float, deltaY: Float): NormalizedCropRect {
    val frameWidth = start.frame.width.coerceAtLeast(1f)
    val frameHeight = start.frame.height.coerceAtLeast(1f)
    val pointerStart = start.corner.point(start.crop.toPageFrame(start.frame))
    val pointerX = ((pointerStart.x + deltaX - start.frame.left) / frameWidth).coerceIn(0f, 1f)
    val pointerY = ((pointerStart.y + deltaY - start.frame.top) / frameHeight).coerceIn(0f, 1f)

    val minSize = 0.08f
    return when (start.corner) {
        ResizeCorner.TopLeft -> NormalizedCropRect(
            left = pointerX.coerceIn(0f, start.crop.right - minSize),
            top = pointerY.coerceIn(0f, start.crop.bottom - minSize),
            right = start.crop.right,
            bottom = start.crop.bottom
        )
        ResizeCorner.TopRight -> NormalizedCropRect(
            left = start.crop.left,
            top = pointerY.coerceIn(0f, start.crop.bottom - minSize),
            right = pointerX.coerceIn(start.crop.left + minSize, 1f),
            bottom = start.crop.bottom
        )
        ResizeCorner.BottomRight -> NormalizedCropRect(
            left = start.crop.left,
            top = start.crop.top,
            right = pointerX.coerceIn(start.crop.left + minSize, 1f),
            bottom = pointerY.coerceIn(start.crop.top + minSize, 1f)
        )
        ResizeCorner.BottomLeft -> NormalizedCropRect(
            left = pointerX.coerceIn(0f, start.crop.right - minSize),
            top = start.crop.top,
            right = start.crop.right,
            bottom = pointerY.coerceIn(start.crop.top + minSize, 1f)
        )
    }.sanitized(minSize)
}

private fun cropFromEdge(start: CropEdgeStart, deltaX: Float, deltaY: Float): NormalizedCropRect {
    val frameWidth = start.frame.width.coerceAtLeast(1f)
    val frameHeight = start.frame.height.coerceAtLeast(1f)
    val minSize = .08f
    return when (start.edge) {
        CropEdge.Top -> start.crop.copy(
            top = (start.crop.top + deltaY / frameHeight).coerceIn(0f, start.crop.bottom - minSize)
        )
        CropEdge.Right -> start.crop.copy(
            right = (start.crop.right + deltaX / frameWidth).coerceIn(start.crop.left + minSize, 1f)
        )
        CropEdge.Bottom -> start.crop.copy(
            bottom = (start.crop.bottom + deltaY / frameHeight).coerceIn(start.crop.top + minSize, 1f)
        )
        CropEdge.Left -> start.crop.copy(
            left = (start.crop.left + deltaX / frameWidth).coerceIn(0f, start.crop.right - minSize)
        )
    }.sanitized(minSize)
}

private fun rotatePoint(point: UPoint, center: UPoint, degrees: Float): UPoint {
    if (degrees == 0f) return point
    val radians = degrees * PI.toFloat() / 180f
    val cosine = cos(radians)
    val sine = sin(radians)
    val dx = point.x - center.x
    val dy = point.y - center.y
    return UPoint(
        x = center.x + dx * cosine - dy * sine,
        y = center.y + dx * sine + dy * cosine
    )
}

private fun rotateVector(x: Float, y: Float, degrees: Float): UPoint {
    val radians = degrees * PI.toFloat() / 180f
    val cosine = cos(radians)
    val sine = sin(radians)
    return UPoint(x * cosine - y * sine, x * sine + y * cosine)
}
