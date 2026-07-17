@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.feng.suixinji.ui.plot

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 图形数字化交互 UI — M7 里程碑。
 *
 * 流程：
 *   1. 从相册选择图片
 *   2. 进入校准模式：依次点击 (x_min_pixel, y_min_pixel)、(x_max_pixel, y_max_pixel)，
 *      同时输入对应的数据坐标 (xMin, yMin)、(xMax, yMax)
 *   3. 进入拾色模式：点击曲线上的代表点拾取颜色
 *   4. 进入提取模式：自动扫描全图提取数据点
 *   5. 预览结果 → 确认生成 PlotContent
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PlotDigitizerSheet(
    onDismiss: () -> Unit,
    onConfirm: (PlotContent) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    // 状态机：选图 → 校准 → 拾色 → 提取 → 完成
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var phase by remember { mutableStateOf(DigitizerPhase.SelectImage) }
    // 校准
    var calibrationAnchors by remember { mutableStateOf<List<PlotDigitizer.CalibrationAnchor>>(emptyList()) }
    var xMin by remember { mutableStateOf("0") }
    var xMax by remember { mutableStateOf("10") }
    var yMin by remember { mutableStateOf("0") }
    var yMax by remember { mutableStateOf("10") }
    // 拾色
    var pickedColor by remember { mutableStateOf(0xFFFF0000.toInt()) }
    var colorTolerance by remember { mutableStateOf(60f) }
    var matchMode by remember { mutableStateOf(PlotDigitizer.MatchMode.Rgb) }
    // 提取结果
    var extractedPoints by remember { mutableStateOf<List<Pair<Double, Double>>>(emptyList()) }
    // 图像显示尺寸（用于把点击坐标映射到 bitmap 像素）
    var imageDisplaySize by remember { mutableStateOf(Size.Zero) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val bmp = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        android.graphics.BitmapFactory.decodeStream(input)
                    }
                }.getOrNull()
            }
            if (bmp != null) {
                bitmap = bmp
                phase = DigitizerPhase.Calibrate
                calibrationAnchors = emptyList()
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("图形数字化", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                TextButton(onClick = onDismiss) { Text("取消") }
            }

            // 阶段 1：选择图片
            if (phase == DigitizerPhase.SelectImage) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    onClick = { imagePicker.launch("image/*") },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        Modifier.padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(40.dp))
                        Text("从相册选择图片", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "支持截图、论文图表、扫描件等\n点击后进入 4 点校准流程",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }

            // 阶段 2-4：显示图像 + 操作
            bitmap?.let { bmp ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(bmp.width.toFloat() / bmp.height.toFloat())
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Black),
                ) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit,
                    )
                    // 校准点可视化
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(phase) {
                                if (phase == DigitizerPhase.Calibrate || phase == DigitizerPhase.PickColor) {
                                    detectTapGestures { offset ->
                                        handleImageTap(
                                            offset = offset,
                                            displaySize = imageDisplaySize,
                                            bmp = bmp,
                                            phase = phase,
                                            calibrationAnchors = calibrationAnchors,
                                            xMin = xMin.toDoubleOrNull() ?: 0.0,
                                            xMax = xMax.toDoubleOrNull() ?: 10.0,
                                            yMin = yMin.toDoubleOrNull() ?: 0.0,
                                            yMax = yMax.toDoubleOrNull() ?: 10.0,
                                            onAddAnchor = { calibrationAnchors = calibrationAnchors + it },
                                            onPickColor = { pickedColor = it },
                                        )
                                    }
                                }
                            }
                            .pointerInput(Unit) {
                                // 跟踪图像显示尺寸
                            },
                    ) {
                        imageDisplaySize = Size(size.width, size.height)
                        // 绘制校准锚点
                        calibrationAnchors.forEachIndexed { i, anchor ->
                            val px = anchor.pixelX / bmp.width * size.width
                            val py = anchor.pixelY / bmp.height * size.height
                            drawCircle(
                                color = Color(0xFF1A73E8),
                                radius = 12f,
                                center = Offset(px, py),
                            )
                            drawCircle(
                                color = Color.White,
                                radius = 6f,
                                center = Offset(px, py),
                            )
                        }
                        // 绘制拾色十字
                        if (phase == DigitizerPhase.PickColor) {
                            drawCircle(
                                color = Color(pickedColor),
                                radius = 14f,
                                center = Offset(size.width / 2, size.height / 2),
                                style = Stroke(width = 3f),
                            )
                        }
                        // 绘制提取结果
                        if (extractedPoints.isNotEmpty()) {
                            val calibration = PlotDigitizer.Calibration.fromAnchors(calibrationAnchors)
                            if (calibration != null) {
                                val pixelPoints = extractedPoints.map { (dx, dy) ->
                                    val (px, py) = calibration.toPixel(dx, dy)
                                    Offset(
                                        px / bmp.width * size.width,
                                        py / bmp.height * size.height,
                                    )
                                }
                                val path = Path()
                                pixelPoints.forEachIndexed { i, p ->
                                    if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
                                }
                                drawPath(path, Color(0xFFE53935), style = Stroke(width = 3f))
                                pixelPoints.forEach { p ->
                                    drawCircle(Color(0xFFE53935), 4f, p)
                                }
                            }
                        }
                    }
                }

                // 阶段指示器
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DigitizerPhase.entries.forEach { p ->
                        AssistChip(
                            onClick = { if (p.ordinal <= phase.ordinal) phase = p },
                            label = { Text(p.label, style = MaterialTheme.typography.labelSmall) },
                            leadingIcon = if (phase == p) {
                                { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(14.dp)) }
                            } else null,
                        )
                    }
                }

                when (phase) {
                    DigitizerPhase.Calibrate -> CalibratePanel(
                        xMin = xMin, xMax = xMax, yMin = yMin, yMax = yMax,
                        anchorCount = calibrationAnchors.size,
                        onXMinChange = { xMin = it },
                        onXMaxChange = { xMax = it },
                        onYMinChange = { yMin = it },
                        onYMaxChange = { yMax = it },
                        onReset = { calibrationAnchors = emptyList() },
                        onNext = { phase = DigitizerPhase.PickColor },
                    )
                    DigitizerPhase.PickColor -> PickColorPanel(
                        pickedColor = pickedColor,
                        tolerance = colorTolerance,
                        matchMode = matchMode,
                        onToleranceChange = { colorTolerance = it },
                        onModeChange = { matchMode = it },
                        onNext = { phase = DigitizerPhase.Extract },
                    )
                    DigitizerPhase.Extract -> ExtractPanel(
                        pointCount = extractedPoints.size,
                        onExtract = {
                            val calibration = PlotDigitizer.Calibration.fromAnchors(calibrationAnchors)
                            if (calibration != null) {
                                extractedPoints = PlotDigitizer.extractCurve(
                                    bitmap = bmp,
                                    calibration = calibration,
                                    config = PlotDigitizer.ColorMatchConfig(
                                        targetColor = pickedColor,
                                        tolerance = colorTolerance,
                                        mode = matchMode,
                                    ),
                                )
                            }
                        },
                        onConfirm = {
                            val calibration = PlotDigitizer.Calibration.fromAnchors(calibrationAnchors)
                            if (calibration != null && extractedPoints.isNotEmpty()) {
                                val series = PlotDigitizer.toSeries(extractedPoints)
                                val content = PlotContent(
                                    title = "数字化曲线",
                                    xAxis = PlotAxis("x"),
                                    yAxis = PlotAxis("y"),
                                    series = listOf(series),
                                    columns = listOf(
                                        PlotColumn(
                                            name = "x",
                                            type = PlotColumnType.Numeric,
                                            values = extractedPoints.map { it.first }.toDoubleArray(),
                                        ),
                                        PlotColumn(
                                            name = "y",
                                            type = PlotColumnType.Numeric,
                                            values = extractedPoints.map { it.second }.toDoubleArray(),
                                        ),
                                    ),
                                )
                                onConfirm(content)
                            }
                        },
                    )
                    else -> {}
                }
            }
        }
    }
}

private enum class DigitizerPhase(val label: String) {
    SelectImage("选图"),
    Calibrate("校准"),
    PickColor("拾色"),
    Extract("提取"),
}

private fun handleImageTap(
    offset: Offset,
    displaySize: Size,
    bmp: Bitmap,
    phase: DigitizerPhase,
    calibrationAnchors: List<PlotDigitizer.CalibrationAnchor>,
    xMin: Double, xMax: Double, yMin: Double, yMax: Double,
    onAddAnchor: (PlotDigitizer.CalibrationAnchor) -> Unit,
    onPickColor: (Int) -> Unit,
) {
    if (displaySize == Size.Zero) return
    // 把显示坐标转换为 bitmap 像素坐标
    val px = (offset.x / displaySize.width * bmp.width).toInt().coerceIn(0, bmp.width - 1)
    val py = (offset.y / displaySize.height * bmp.height).toInt().coerceIn(0, bmp.height - 1)
    when (phase) {
        DigitizerPhase.Calibrate -> {
            // 前 2 点为 (xMin, yMin)、后 2 点为 (xMax, yMax)
            val (dataX, dataY) = when (calibrationAnchors.size) {
                0 -> xMin to yMin
                1 -> xMax to yMin
                2 -> xMin to yMax
                else -> xMax to yMax
            }
            onAddAnchor(
                PlotDigitizer.CalibrationAnchor(
                    pixelX = px.toFloat(),
                    pixelY = py.toFloat(),
                    dataX = dataX,
                    dataY = dataY,
                )
            )
        }
        DigitizerPhase.PickColor -> {
            onPickColor(bmp.getPixel(px, py))
        }
        else -> {}
    }
}

@Composable
private fun CalibratePanel(
    xMin: String, xMax: String, yMin: String, yMax: String,
    anchorCount: Int,
    onXMinChange: (String) -> Unit,
    onXMaxChange: (String) -> Unit,
    onYMinChange: (String) -> Unit,
    onYMaxChange: (String) -> Unit,
    onReset: () -> Unit,
    onNext: () -> Unit,
) {
    Text(
        when (anchorCount) {
            0 -> "点击图像左下角 (对应 xMin, yMin)"
            1 -> "点击图像右下角 (对应 xMax, yMin)"
            2 -> "点击图像左上角 (对应 xMin, yMax)"
            3 -> "点击图像右上角 (对应 xMax, yMax)"
            else -> "4 点已采集，可继续或下一步"
        },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.primary,
    )
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedTextField(
            value = xMin, onValueChange = onXMinChange,
            label = { Text("x min") },
            modifier = Modifier.weight(1f),
            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
            singleLine = true,
        )
        OutlinedTextField(
            value = xMax, onValueChange = onXMaxChange,
            label = { Text("x max") },
            modifier = Modifier.weight(1f),
            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
            singleLine = true,
        )
    }
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedTextField(
            value = yMin, onValueChange = onYMinChange,
            label = { Text("y min") },
            modifier = Modifier.weight(1f),
            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
            singleLine = true,
        )
        OutlinedTextField(
            value = yMax, onValueChange = onYMaxChange,
            label = { Text("y max") },
            modifier = Modifier.weight(1f),
            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
            singleLine = true,
        )
    }
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = onReset) {
            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("重置锚点")
        }
        Spacer(Modifier.weight(1f))
        Button(
            onClick = onNext,
            enabled = anchorCount >= 2,
        ) { Text("下一步") }
    }
}

@Composable
private fun PickColorPanel(
    pickedColor: Int,
    tolerance: Float,
    matchMode: PlotDigitizer.MatchMode,
    onToleranceChange: (Float) -> Unit,
    onModeChange: (PlotDigitizer.MatchMode) -> Unit,
    onNext: () -> Unit,
) {
    Text("点击曲线上的代表颜色点拾取", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = Color(pickedColor),
            modifier = Modifier.size(36.dp),
        ) {}
        Spacer(Modifier.width(12.dp))
        Text("当前颜色: #${Integer.toHexString(pickedColor).uppercase()}", style = MaterialTheme.typography.bodyMedium)
    }
    Text("颜色容差: ${tolerance.toInt()}", style = MaterialTheme.typography.labelMedium)
    Slider(
        value = tolerance,
        onValueChange = onToleranceChange,
        valueRange = 10f..200f,
    )
    Text("匹配模式", style = MaterialTheme.typography.labelMedium)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(
            PlotDigitizer.MatchMode.Rgb to "RGB 距离",
            PlotDigitizer.MatchMode.Hue to "色相",
            PlotDigitizer.MatchMode.Brightness to "亮度",
        ).forEach { (mode, label) ->
            FilterChip(
                selected = matchMode == mode,
                onClick = { onModeChange(mode) },
                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
            )
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Button(onClick = onNext) { Text("下一步") }
    }
}

@Composable
private fun ExtractPanel(
    pointCount: Int,
    onExtract: () -> Unit,
    onConfirm: () -> Unit,
) {
    Text(
        if (pointCount == 0) "点击「开始提取」自动扫描曲线"
        else "已提取 $pointCount 个数据点，可重新提取或确认生成图表",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.primary,
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            onClick = onExtract,
            modifier = Modifier.weight(1f),
        ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text(if (pointCount == 0) "开始提取" else "重新提取")
        }
        Button(
            onClick = onConfirm,
            enabled = pointCount > 0,
            modifier = Modifier.weight(1f),
        ) {
            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text("确认生成")
        }
    }
}
