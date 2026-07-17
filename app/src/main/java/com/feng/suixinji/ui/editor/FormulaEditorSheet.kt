package com.feng.suixinji.ui.editor

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * 公式编辑器：Material 3 Expressive 底部弹窗。
 * 上方实时原生渲染预览，下方 LaTeX 输入框 + 数学/物理/化学三类模板与常用符号，
 * 点选即插入光标处。全程离线渲染（FormulaEngine），无 WebView。
 */

/** 一条可插入的模板：chip 上渲染 [preview]，点击后在光标处插入 [insert]。 */
private data class FormulaSnippet(
    val insert: String,
    val preview: String = insert,
    /** 插入后光标相对片段起点的偏移；-1 表示落到片段末尾。 */
    val cursorOffset: Int = -1,
)

private enum class FormulaCategory(val label: String) { Math("数学"), Physics("物理"), Chemistry("化学") }

private val MATH_TEMPLATES = listOf(
    FormulaSnippet("\\frac{a}{b}", cursorOffset = 6),
    FormulaSnippet("x^{2}", cursorOffset = 3),
    FormulaSnippet("x_{i}", cursorOffset = 3),
    FormulaSnippet("\\sqrt{x}", cursorOffset = 6),
    FormulaSnippet("\\sqrt[n]{x}", cursorOffset = 7),
    FormulaSnippet("\\sum_{i=1}^{n}", preview = "\\sum_{i=1}^{n} i"),
    FormulaSnippet("\\int_{a}^{b}", preview = "\\int_{a}^{b} f(x)\\,dx"),
    FormulaSnippet("\\lim_{x \\to \\infty}", preview = "\\lim_{x \\to \\infty} f(x)"),
    FormulaSnippet("\\log_{a}{x}", cursorOffset = 6),
    FormulaSnippet("\\begin{pmatrix} a & b \\\\ c & d \\end{pmatrix}"),
    FormulaSnippet(
        "\\begin{cases} x + y = 1 \\\\ x - y = 3 \\end{cases}",
        preview = "\\begin{cases} x+y=1 \\\\ x-y=3 \\end{cases}",
    ),
    FormulaSnippet("x = \\frac{-b \\pm \\sqrt{b^{2}-4ac}}{2a}"),
)

private val PHYSICS_TEMPLATES = listOf(
    FormulaSnippet("E = mc^{2}"),
    FormulaSnippet("\\vec{F} = m\\vec{a}"),
    FormulaSnippet("v = v_{0} + at"),
    FormulaSnippet("E_{k} = \\frac{1}{2}mv^{2}"),
    FormulaSnippet("F = G\\frac{m_{1}m_{2}}{r^{2}}"),
    FormulaSnippet("U = IR"),
    FormulaSnippet("P = \\frac{W}{t}"),
    FormulaSnippet("\\lambda = \\frac{h}{p}"),
    FormulaSnippet("\\Delta x \\cdot \\Delta p \\geq \\frac{\\hbar}{2}"),
    FormulaSnippet("Q = cm\\Delta t"),
)

private val CHEMISTRY_TEMPLATES = listOf(
    FormulaSnippet("\\ce{2H2 + O2 ->[点燃] 2H2O}"),
    FormulaSnippet("\\ce{CaCO3 ->[\\Delta] CaO + CO2 ^}"),
    FormulaSnippet("\\ce{N2 + 3H2 <=> 2NH3}"),
    FormulaSnippet("\\ce{NaOH + HCl -> NaCl + H2O}"),
    FormulaSnippet("\\ce{SO4^{2-}}"),
    FormulaSnippet("\\ce{Fe^{3+}}"),
    FormulaSnippet("\\ce{CuSO4*5H2O}"),
    // 有机结构简式：单键 / 双键 / 三键
    FormulaSnippet("\\ce{CH3-CH2-OH}"),
    FormulaSnippet("\\ce{CH2=CH2}"),
    FormulaSnippet("\\ce{HC#CH}"),
    // 键线式结构（chemfig-lite）：锯齿链 / 凯库勒苯环 / 环上取代基
    FormulaSnippet("\\chemfig{CH_3-CH_2-OH}"),
    FormulaSnippet("\\chemfig{*6(=-=-=)}"),
    FormulaSnippet("\\chemfig{*6(=-=(-OH)-=)}"),
    FormulaSnippet("\\chemfig{CH_3-CH(-[:90]OH)-CH_3}"),
    FormulaSnippet("\\benzene"),
    FormulaSnippet("\\ce{}", cursorOffset = 4),
)

/** 每类下方的一行常用符号（插入内容 to 展示字符）。 */
private val MATH_SYMBOLS = listOf(
    "\\pm " to "±", "\\times " to "×", "\\div " to "÷", "\\cdot " to "⋅",
    "\\leq " to "≤", "\\geq " to "≥", "\\neq " to "≠", "\\approx " to "≈",
    "\\infty " to "∞", "\\pi " to "π", "\\alpha " to "α", "\\beta " to "β",
    "\\theta " to "θ", "\\rightarrow " to "→", "\\in " to "∈", "\\cup " to "∪", "\\cap " to "∩",
)

private val PHYSICS_SYMBOLS = listOf(
    "\\Delta " to "Δ", "\\lambda " to "λ", "\\omega " to "ω", "\\mu " to "μ",
    "\\nu " to "ν", "\\rho " to "ρ", "\\hbar " to "ħ", "^{\\circ} " to "°",
    "\\propto " to "∝", "\\varepsilon " to "ε", "\\phi " to "φ", "\\tau " to "τ",
)

private val CHEMISTRY_SYMBOLS = listOf(
    "<=> " to "⇌", "-> " to "→", "^ " to "↑", "v " to "↓",
    "\\Delta " to "Δ", "^{2+}" to "²⁺", "^{2-}" to "²⁻", "*" to "·",
    "-" to "−", "=" to "＝", "#" to "≡", "\\benzene " to "⬡",
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun FormulaEditorSheet(
    initialLatex: String,
    isEditing: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var value by remember {
        mutableStateOf(TextFieldValue(initialLatex, TextRange(initialLatex.length)))
    }
    var categoryIndex by rememberSaveable { mutableIntStateOf(0) }
    val category = FormulaCategory.entries[categoryIndex]

    fun insertSnippet(snippet: String, cursorOffset: Int = -1) {
        val selection = value.selection
        val before = value.text.substring(0, selection.min)
        val after = value.text.substring(selection.max)
        val cursor = before.length + if (cursorOffset >= 0) cursorOffset else snippet.length
        value = TextFieldValue(before + snippet + after, TextRange(cursor))
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (isEditing) "编辑公式" else "插入公式",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onDismiss) { Text("取消") }
                Spacer(Modifier.width(4.dp))
                Button(
                    onClick = { if (value.text.isNotBlank()) onConfirm(value.text.trim()) },
                    enabled = value.text.isNotBlank(),
                ) { Text(if (isEditing) "完成" else "插入") }
            }

            // 实时预览：原生渲染，跟随主题色；空输入给占位提示
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(
                        spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                        )
                    ),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 92.dp)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (value.text.isBlank()) {
                        Text(
                            "预览会显示在这里",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    } else {
                        MathFormula(
                            latex = value.text,
                            block = true,
                            fontSize = 24.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
                maxLines = 4,
                shape = RoundedCornerShape(16.dp),
                textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 15.sp),
                placeholder = { Text("输入 LaTeX，例如 \\frac{a}{b} 或 \\ce{2H2 + O2 -> 2H2O}") },
                label = { Text("LaTeX 源码") },
            )

            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                FormulaCategory.entries.forEachIndexed { index, entry ->
                    SegmentedButton(
                        selected = categoryIndex == index,
                        onClick = { categoryIndex = index },
                        shape = SegmentedButtonDefaults.itemShape(index, FormulaCategory.entries.size),
                    ) { Text(entry.label) }
                }
            }

            val templates = when (category) {
                FormulaCategory.Math -> MATH_TEMPLATES
                FormulaCategory.Physics -> PHYSICS_TEMPLATES
                FormulaCategory.Chemistry -> CHEMISTRY_TEMPLATES
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(templates, key = { it.insert }) { snippet ->
                    Surface(
                        onClick = { insertSnippet(snippet.insert, snippet.cursorOffset) },
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = .55f),
                    ) {
                        Box(
                            Modifier
                                .heightIn(min = 52.dp)
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            MathFormula(
                                latex = snippet.preview,
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }
                }
            }

            val symbols = when (category) {
                FormulaCategory.Math -> MATH_SYMBOLS
                FormulaCategory.Physics -> PHYSICS_SYMBOLS
                FormulaCategory.Chemistry -> CHEMISTRY_SYMBOLS
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(symbols, key = { it.first }) { (insert, display) ->
                    Surface(
                        onClick = { insertSnippet(insert) },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    ) {
                        Box(
                            Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(display, style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }
        }
    }
}
