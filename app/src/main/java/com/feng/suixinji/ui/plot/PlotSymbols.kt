package com.feng.suixinji.ui.plot

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import kotlin.math.cos
import kotlin.math.sin

/**
 * 符号形状渲染 — 纯 Kotlin/Compose 实现，移植自 LabPlot Symbol.cpp 的 stylePath()。
 *
 * 所有形状定义在 [-0.5, 0.5] × [-0.5, 0.5] 单位坐标系（边长 1.0），
 * 渲染时通过 DrawScope 的 translate + scale + rotate 变换到目标位置和大小。
 *
 * 注意：Compose Canvas 的 Y 轴向下为正，与 Qt 一致，无需翻转。
 */
object PlotSymbols {

    /**
     * 在 [centers] 给定的屏幕坐标位置绘制 [marker] 形状的符号。
     *
     * @param marker     形状类型
     * @param centers    各数据点的屏幕坐标
     * @param sizePx     符号大小（像素）
     * @param rotation   旋转角度（度）
     * @param strokeColor 描边色
     * @param fillColor   填充色（null = 不填充）
     * @param strokeWidth 描边宽度
     */
    fun DrawScope.drawSymbols(
        marker: PlotMarker,
        centers: List<Offset>,
        sizePx: Float,
        rotation: Float = 0f,
        strokeColor: Color,
        fillColor: Color? = null,
        strokeWidth: Float = 1.5f,
    ) {
        if (marker == PlotMarker.Circle || marker == PlotMarker.Square ||
            marker == PlotMarker.EquilateralTriangle || marker == PlotMarker.RightTriangle ||
            marker == PlotMarker.Diamond || marker == PlotMarker.Pentagon ||
            marker == PlotMarker.Hexagon
        ) {
            // 多边形 / 椭圆类：构造单位路径后逐点缩放/旋转/平移
            val unitPath = buildUnitPath(marker)
            for (center in centers) {
                drawSymbolPath(unitPath, center, sizePx, rotation, strokeColor, fillColor, strokeWidth)
            }
            return
        }
        // 线条类（Plus/Cross/X/Star4/Star5/Asterisk）：直接画线段
        for (center in centers) {
            drawLineSymbol(marker, center, sizePx, rotation, strokeColor, strokeWidth)
        }
    }

    /**
     * 构造单位路径（[-0.5, 0.5]² 坐标系）。
     */
    private fun buildUnitPath(marker: PlotMarker): Path {
        val path = Path()
        when (marker) {
            PlotMarker.Circle -> path.addOvalCentered(Offset(0f, 0f), 0.5f)
            PlotMarker.Square -> {
                path.moveTo(-0.5f, -0.5f); path.lineTo(0.5f, -0.5f)
                path.lineTo(0.5f, 0.5f); path.lineTo(-0.5f, 0.5f); path.close()
            }
            PlotMarker.EquilateralTriangle -> {
                // 顶点在上：(0,-0.5), (-0.5, 0.5), (0.5, 0.5)
                path.moveTo(0f, -0.5f); path.lineTo(-0.5f, 0.5f); path.lineTo(0.5f, 0.5f); path.close()
            }
            PlotMarker.RightTriangle -> {
                // 直角在左下：(-0.5,-0.5), (0.5,0.5), (-0.5,0.5)
                path.moveTo(-0.5f, -0.5f); path.lineTo(0.5f, 0.5f); path.lineTo(-0.5f, 0.5f); path.close()
            }
            PlotMarker.Diamond -> {
                path.moveTo(-0.5f, 0f); path.lineTo(0f, -0.5f); path.lineTo(0.5f, 0f); path.lineTo(0f, 0.5f); path.close()
            }
            PlotMarker.Pentagon -> {
                // 5 顶点：angle = 2π·i/5 - π/2（顶点在上）
                for (i in 0 until 5) {
                    val angle = (2 * Math.PI * i / 5 - Math.PI / 2).toFloat()
                    val x = 0.5f * cos(angle)
                    val y = 0.5f * sin(angle)
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
            }
            PlotMarker.Hexagon -> {
                // 6 顶点：angle = 2π·i/6（顶点在右）
                for (i in 0 until 6) {
                    val angle = (2 * Math.PI * i / 6).toFloat()
                    val x = 0.5f * cos(angle)
                    val y = 0.5f * sin(angle)
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
            }
            else -> {
                // 线条类不应走此分支；返回空路径
                path.moveTo(0f, 0f)
            }
        }
        return path
    }

    /**
     * 在 [center] 处绘制一个单位路径符号（缩放 + 旋转 + 平移）。
     * 通过 DrawScope 的 translate/rotate/scale 作用域实现坐标系变换；
     * strokeWidth 需除以 sizePx 抵消 scale 放大，保持屏幕像素宽度恒定。
     */
    private fun DrawScope.drawSymbolPath(
        unitPath: Path,
        center: Offset,
        sizePx: Float,
        rotation: Float,
        strokeColor: Color,
        fillColor: Color?,
        strokeWidth: Float,
    ) {
        val safeSize = sizePx.coerceAtLeast(0.1f)
        val effectiveStroke = strokeWidth / safeSize
        // 关键：scale/rotate 的 pivot 默认是"绘制区中心"而非当前原点。
        // translate 之后必须显式围绕 Offset.Zero（即符号中心）变换，
        // 否则每个符号都会被甩离画布中心 sizePx 倍距离，全部飞出可见区。
        translate(center.x, center.y) {
            if (rotation != 0f) {
                rotate(rotation, pivot = Offset.Zero) {
                    scale(safeSize, safeSize, pivot = Offset.Zero) {
                        if (fillColor != null) drawPath(unitPath, fillColor, style = Fill)
                        drawPath(unitPath, strokeColor, style = Stroke(width = effectiveStroke))
                    }
                }
            } else {
                scale(safeSize, safeSize, pivot = Offset.Zero) {
                    if (fillColor != null) drawPath(unitPath, fillColor, style = Fill)
                    drawPath(unitPath, strokeColor, style = Stroke(width = effectiveStroke))
                }
            }
        }
    }

    /**
     * 绘制线条类符号（Plus/Cross/X/Star4/Star5/Asterisk）。
     * 公式来自 LabPlot Symbol.cpp 的线条类 moveTo/lineTo 定义。
     */
    private fun DrawScope.drawLineSymbol(
        marker: PlotMarker,
        center: Offset,
        sizePx: Float,
        rotation: Float,
        strokeColor: Color,
        strokeWidth: Float,
    ) {
        val r = sizePx / 2f
        if (rotation != 0f) {
            // 旋转：通过 rotate { ... } 作用域
            rotate(rotation, pivot = center) {
                drawLineSegments(marker, center, r, strokeColor, strokeWidth)
            }
        } else {
            drawLineSegments(marker, center, r, strokeColor, strokeWidth)
        }
    }

    private fun DrawScope.drawLineSegments(
        marker: PlotMarker,
        center: Offset,
        r: Float,
        color: Color,
        strokeWidth: Float,
    ) {
        val cx = center.x
        val cy = center.y
        when (marker) {
            PlotMarker.Plus -> {
                // 十字：垂直 (0,-0.5)→(0,0.5) + 水平 (-0.5,0)→(0.5,0)
                drawLine(color, Offset(cx, cy - r), Offset(cx, cy + r), strokeWidth)
                drawLine(color, Offset(cx - r, cy), Offset(cx + r, cy), strokeWidth)
            }
            PlotMarker.Cross -> {
                // X：(-0.4,-0.5)→(0.4,0.5) + (0.4,-0.5)→(-0.4,0.5)
                val k = 0.4f * r / 0.5f
                drawLine(color, Offset(cx - k, cy - r), Offset(cx + k, cy + r), strokeWidth)
                drawLine(color, Offset(cx + k, cy - r), Offset(cx - k, cy + r), strokeWidth)
            }
            PlotMarker.X -> {
                // 完整 X：对角线满尺寸
                drawLine(color, Offset(cx - r, cy - r), Offset(cx + r, cy + r), strokeWidth)
                drawLine(color, Offset(cx + r, cy - r), Offset(cx - r, cy + r), strokeWidth)
            }
            PlotMarker.Asterisk -> {
                // 三线：垂直 + 两条 60° 斜线 ±(√3/4, ∓0.25)（基于半径 0.5）
                // 单位坐标 √3/4 → 屏幕 (√3/4)*2*r = (√3/2)*r；单位 0.25 → 0.5*r
                drawLine(color, Offset(cx, cy - r), Offset(cx, cy + r), strokeWidth)
                val dx = (Math.sqrt(3.0) / 2.0 * r).toFloat()
                val dy = r * 0.5f
                drawLine(color, Offset(cx - dx, cy - dy), Offset(cx + dx, cy + dy), strokeWidth)
                drawLine(color, Offset(cx + dx, cy - dy), Offset(cx - dx, cy + dy), strokeWidth)
            }
            PlotMarker.Star4 -> {
                // 4 角星：8 顶点（外 0.5，内 0.2）
                drawStarPath(center, r, r * 0.4f, 4, color, strokeWidth, startAngle = -Math.PI / 2)
            }
            PlotMarker.Star5 -> {
                // 5 角星：10 顶点（外 0.5，内 0.2）
                drawStarPath(center, r, r * 0.4f, 5, color, strokeWidth, startAngle = -Math.PI / 2)
            }
            else -> { /* 多边形类不走此分支 */ }
        }
    }

    /**
     * 绘制 N 角星（外半径 rOuter，内半径 rInner）。
     */
    private fun DrawScope.drawStarPath(
        center: Offset,
        rOuter: Float,
        rInner: Float,
        points: Int,
        color: Color,
        strokeWidth: Float,
        startAngle: Double,
    ) {
        val path = Path()
        val total = points * 2
        for (i in 0 until total) {
            val angle = startAngle + Math.PI * i / points
            val r = if (i % 2 == 0) rOuter else rInner
            val x = center.x + r * cos(angle).toFloat()
            val y = center.y + r * sin(angle).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        drawPath(path, color = color, style = Stroke(width = strokeWidth))
    }

    /** Path.addOvalCentered 不存在，用 arcTo 模拟 */
    private fun Path.addOvalCentered(center: Offset, radius: Float) {
        val rect = androidx.compose.ui.geometry.Rect(
            center.x - radius, center.y - radius,
            center.x + radius, center.y + radius
        )
        addOval(rect)
    }
}
