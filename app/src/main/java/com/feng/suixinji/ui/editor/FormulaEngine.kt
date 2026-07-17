package com.feng.suixinji.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min

/*
 * 原生 LaTeX 公式渲染引擎（数学 / 物理 / 化学）。
 *
 * 之前的 KatexMath 依赖 WebView + jsDelivr CDN，在无网或大陆网络下整块空白。
 * 这里用纯 Compose 实现一个 LaTeX 子集：递归下降解析成节点树，再按
 * TeX 的盒式模型排版（每个盒子有 width/ascent/descent），最后画到 Canvas。
 * 完全离线、跟随主题配色、可在画布元素与 Markdown 流式渲染中复用。
 *
 * 支持子集：分式、上下标、根式、希腊字母、装饰符(vec/hat/bar/dot…)、
 * 大型算符(∑∫lim…带极限)、\left\right 自适应定界符、矩阵/方程组环境、
 * \text、\xrightarrow 条件箭头、\overset/\underset，以及 mhchem 风格的
 * \ce{...} 化学式速记（自动下标、电荷上标、⇌/→ 反应箭头、聚集态）。
 */

// ---------------------------------------------------------------------------
// 节点树
// ---------------------------------------------------------------------------

private enum class SymClass { Ord, Bin, Rel, Open, Close, Punct, Func }

private sealed interface MathNode
private data class MRow(val children: List<MathNode>) : MathNode
private data class MSym(
    val text: String,
    val cls: SymClass = SymClass.Ord,
    val italic: Boolean = false,
    val bold: Boolean = false,
    val error: Boolean = false,
) : MathNode

private data class MFrac(val num: MathNode, val den: MathNode, val bar: Boolean = true) : MathNode
private data class MScript(val base: MathNode, val sub: MathNode?, val sup: MathNode?) : MathNode
private data class MSqrt(val index: MathNode?, val body: MathNode) : MathNode
private data class MAccent(val kind: String, val body: MathNode) : MathNode
private data class MFence(val left: String?, val right: String?, val body: MathNode) : MathNode
private data class MBigOp(val glyph: String, val textOp: Boolean, val sub: MathNode?, val sup: MathNode?) : MathNode
private data class MSpace(val em: Float) : MathNode
private data class MLabeledArrow(val glyph: String, val above: MathNode?, val below: MathNode?) : MathNode
private data class MOverUnder(val base: MathNode, val over: MathNode?, val under: MathNode?) : MathNode
private data class MMatrix(
    val rows: List<List<MathNode>>,
    val left: String?,
    val right: String?,
    val align: Char, // 'c' 居中 / 'l' 左对齐 / 'a' aligned 环境的右左交替
) : MathNode

/** 化学环状骨架：正多边形，可带芳香环内圈（苯环）。 */
private data class MChemRing(val sides: Int, val aromatic: Boolean) : MathNode

/** chemfig-lite 键线式结构：原子顶点 + 键段（单位坐标，排版时按字号缩放）。 */
private data class CfAtom(val x: Float, val y: Float, val label: String?)
private data class CfBond(
    val a: Int,
    val b: Int,
    val order: Int,
    /** 环内双键的第二条线要朝环心偏移，这里记录所属环心（单位坐标）；非环键为 NaN。 */
    val ringCx: Float = Float.NaN,
    val ringCy: Float = Float.NaN,
)
private data class MChemStruct(val atoms: List<CfAtom>, val bonds: List<CfBond>) : MathNode

// ---------------------------------------------------------------------------
// 符号表
// ---------------------------------------------------------------------------

private val GREEK = mapOf(
    "alpha" to "α", "beta" to "β", "gamma" to "γ", "delta" to "δ",
    "epsilon" to "ε", "varepsilon" to "ε", "zeta" to "ζ", "eta" to "η",
    "theta" to "θ", "vartheta" to "ϑ", "iota" to "ι", "kappa" to "κ",
    "lambda" to "λ", "mu" to "μ", "nu" to "ν", "xi" to "ξ", "omicron" to "ο",
    "pi" to "π", "varpi" to "ϖ", "rho" to "ρ", "varrho" to "ϱ",
    "sigma" to "σ", "varsigma" to "ς", "tau" to "τ", "upsilon" to "υ",
    "phi" to "φ", "varphi" to "φ", "chi" to "χ", "psi" to "ψ", "omega" to "ω",
    "Gamma" to "Γ", "Delta" to "Δ", "Theta" to "Θ", "Lambda" to "Λ",
    "Xi" to "Ξ", "Pi" to "Π", "Sigma" to "Σ", "Upsilon" to "Υ",
    "Phi" to "Φ", "Psi" to "Ψ", "Omega" to "Ω",
)

private val BIN_SYMBOLS = mapOf(
    "pm" to "±", "mp" to "∓", "times" to "×", "div" to "÷", "cdot" to "⋅",
    "ast" to "∗", "star" to "⋆", "bullet" to "•", "oplus" to "⊕", "ominus" to "⊖",
    "otimes" to "⊗", "odot" to "⊙", "cup" to "∪", "cap" to "∩",
    "wedge" to "∧", "vee" to "∨", "land" to "∧", "lor" to "∨", "setminus" to "∖",
)

private val REL_SYMBOLS = mapOf(
    "le" to "≤", "leq" to "≤", "ge" to "≥", "geq" to "≥", "ne" to "≠", "neq" to "≠",
    "approx" to "≈", "equiv" to "≡", "sim" to "∼", "simeq" to "≃", "cong" to "≅",
    "propto" to "∝", "ll" to "≪", "gg" to "≫", "doteq" to "≐", "asymp" to "≍",
    "in" to "∈", "notin" to "∉", "ni" to "∋",
    "subset" to "⊂", "supset" to "⊃", "subseteq" to "⊆", "supseteq" to "⊇",
    "perp" to "⊥", "parallel" to "∥", "mid" to "∣",
    "to" to "→", "rightarrow" to "→", "leftarrow" to "←", "gets" to "←",
    "Rightarrow" to "⇒", "Leftarrow" to "⇐", "implies" to "⇒", "iff" to "⇔",
    "leftrightarrow" to "↔", "Leftrightarrow" to "⇔", "mapsto" to "↦",
    "uparrow" to "↑", "downarrow" to "↓", "updownarrow" to "↕",
    "longrightarrow" to "⟶", "longleftarrow" to "⟵",
    "rightleftharpoons" to "⇌", "leftharpoonup" to "↼", "rightharpoonup" to "⇀",
)

private val ORD_SYMBOLS = mapOf(
    "infty" to "∞", "partial" to "∂", "nabla" to "∇", "hbar" to "ℏ", "ell" to "ℓ",
    "imath" to "ı", "jmath" to "ȷ", "prime" to "′", "degree" to "°", "circ" to "∘",
    "angle" to "∠", "triangle" to "△", "square" to "□", "diamond" to "◇",
    "forall" to "∀", "exists" to "∃", "nexists" to "∄",
    "emptyset" to "∅", "varnothing" to "∅", "aleph" to "ℵ",
    "Re" to "ℜ", "Im" to "ℑ", "wp" to "℘",
    "cdots" to "⋯", "ldots" to "…", "dots" to "…", "vdots" to "⋮", "ddots" to "⋱",
    "therefore" to "∴", "because" to "∵", "neg" to "¬", "lnot" to "¬",
    "top" to "⊤", "bot" to "⊥", "dagger" to "†", "ddagger" to "‡",
    "AA" to "Å", "permil" to "‰", "checkmark" to "✓",
)

private val FUNCTIONS = setOf(
    "sin", "cos", "tan", "cot", "sec", "csc", "arcsin", "arccos", "arctan",
    "sinh", "cosh", "tanh", "coth", "log", "ln", "lg", "exp", "det", "gcd",
    "max", "min", "sup", "inf", "arg", "deg", "dim", "ker", "Pr", "mod",
)

private val BIG_OPS = mapOf(
    "sum" to "∑", "prod" to "∏", "coprod" to "∐",
    "int" to "∫", "oint" to "∮", "iint" to "∬", "iiint" to "∭",
    "bigcup" to "⋃", "bigcap" to "⋂", "bigoplus" to "⨁", "bigotimes" to "⨂", "bigvee" to "⋁", "bigwedge" to "⋀",
)

/** ∫ 类算符的上下限放在右侧而不是正上下方。 */
private val SIDE_LIMIT_OPS = setOf("∫", "∮", "∬", "∭")

private val DELIMS = mapOf(
    "(" to "(", ")" to ")", "[" to "[", "]" to "]", "{" to "{", "}" to "}",
    "\\{" to "{", "\\}" to "}", "|" to "|", "\\|" to "‖", "." to "",
    "langle" to "⟨", "rangle" to "⟩", "lceil" to "⌈", "rceil" to "⌉",
    "lfloor" to "⌊", "rfloor" to "⌋", "lvert" to "|", "rvert" to "|",
    "lVert" to "‖", "rVert" to "‖",
)

private val BLACKBOARD = mapOf(
    'R' to "ℝ", 'N' to "ℕ", 'Z' to "ℤ", 'Q' to "ℚ", 'C' to "ℂ", 'P' to "ℙ", 'H' to "ℍ", 'E' to "𝔼",
)

// ---------------------------------------------------------------------------
// 解析器
// ---------------------------------------------------------------------------

private class LatexParseException(message: String) : Exception(message)

private class LatexParser(private val src: String) {
    private var pos = 0
    private var depthGuard = 0

    fun parse(): MathNode {
        val lines = mutableListOf<MathNode>()
        while (true) {
            lines += MRow(parseNodes(topLevel = true))
            if (pos < src.length) continue else break
        }
        return if (lines.size == 1) lines.first() else MMatrix(lines.map { listOf(it) }, null, null, 'c')
    }

    private fun peek(): Char? = src.getOrNull(pos)

    private fun skipSpaces() {
        while (pos < src.length && src[pos].isWhitespace()) pos++
    }

    /**
     * 解析一串节点；`stopAtBrace` 在遇到未配对的 '}' 时停止（不消费），
     * `stopCommands` 命中命令名时停止（不消费，命令名留给上层处理）。
     * `topLevel` 时 `\\` 作为换行分隔，消费后停止本行。
     */
    private fun parseNodes(
        stopAtBrace: Boolean = false,
        stopCommands: Set<String> = emptySet(),
        topLevel: Boolean = false,
    ): List<MathNode> {
        if (depthGuard++ > 120) throw LatexParseException("nesting too deep")
        val nodes = mutableListOf<MathNode>()
        try {
            loop@ while (pos < src.length) {
                skipSpaces()
                val c = peek() ?: break
                when (c) {
                    '}' -> { if (stopAtBrace) break@loop else { pos++ } }
                    '{' -> { pos++; nodes += MRow(parseNodes(stopAtBrace = true)); expect('}') }
                    '^', '_' -> { pos++; attachScript(nodes, c == '^', parseArg()) }
                    '\'' -> {
                        var count = 0
                        while (peek() == '\'') { pos++; count++ }
                        attachScript(nodes, sup = true, arg = MSym("′".repeat(count)))
                    }
                    '&' -> { pos++; nodes += MSpace(0.6f) }
                    '%' -> { while (pos < src.length && src[pos] != '\n') pos++ }
                    '\\' -> {
                        if (src.getOrNull(pos + 1) == '\\') {
                            if (topLevel) { pos += 2; break@loop }
                            pos += 2; nodes += MSpace(0.5f)
                            continue@loop
                        }
                        val save = pos
                        val name = readCommandName()
                        if (name in stopCommands) { pos = save; break@loop }
                        nodes += parseCommand(name) ?: continue@loop
                    }
                    else -> { pos++; charAtom(c)?.let { nodes += it } }
                }
            }
        } finally {
            depthGuard--
        }
        return nodes
    }

    private fun expect(char: Char) {
        if (peek() == char) pos++ else throw LatexParseException("expected '$char'")
    }

    /** 读取 `\name` 的命令名；单个非字母字符也构成命令（如 `\,` `\{`）。 */
    private fun readCommandName(): String {
        pos++ // 跳过反斜杠
        val start = pos
        if (pos < src.length && src[pos].isLetter()) {
            while (pos < src.length && src[pos].isLetter()) pos++
            return src.substring(start, pos)
        }
        if (pos < src.length) { pos++; return src.substring(start, pos) }
        return ""
    }

    /** 上下标/命令的单参数：花括号组或单个原子。 */
    private fun parseArg(): MathNode {
        skipSpaces()
        return when (peek()) {
            null -> MRow(emptyList())
            '{' -> { pos++; val row = MRow(parseNodes(stopAtBrace = true)); expect('}'); row }
            '\\' -> {
                val name = readCommandName()
                parseCommand(name) ?: MRow(emptyList())
            }
            else -> { val c = src[pos]; pos++; charAtom(c) ?: MRow(emptyList()) }
        }
    }

    /** 读取 `[...]` 可选参数的原始内容（考虑花括号嵌套）。 */
    private fun readOptionalRaw(): String? {
        skipSpaces()
        if (peek() != '[') return null
        pos++
        val start = pos
        var depth = 0
        while (pos < src.length) {
            val c = src[pos]
            if (c == '{') depth++
            if (c == '}') depth--
            if (c == ']' && depth == 0) { val raw = src.substring(start, pos); pos++; return raw }
            pos++
        }
        throw LatexParseException("missing ']'")
    }

    /** 读取 `{...}` 的原始内容（考虑嵌套），用于 \text、\ce、环境体。 */
    private fun readRawGroup(): String {
        skipSpaces()
        if (peek() != '{') throw LatexParseException("expected '{'")
        pos++
        val start = pos
        var depth = 0
        while (pos < src.length) {
            val c = src[pos]
            if (c == '{') depth++
            if (c == '}') {
                if (depth == 0) { val raw = src.substring(start, pos); pos++; return raw }
                depth--
            }
            pos++
        }
        throw LatexParseException("missing '}'")
    }

    private fun attachScript(nodes: MutableList<MathNode>, sup: Boolean, arg: MathNode) {
        val base = nodes.removeLastOrNull() ?: MRow(emptyList())
        nodes += when {
            base is MScript -> if (sup) base.copy(sup = base.sup ?: arg) else base.copy(sub = base.sub ?: arg)
            base is MBigOp -> if (sup) base.copy(sup = base.sup ?: arg) else base.copy(sub = base.sub ?: arg)
            else -> if (sup) MScript(base, null, arg) else MScript(base, arg, null)
        }
    }

    private fun charAtom(c: Char): MathNode? = when {
        c.isLetter() -> MSym(c.toString(), SymClass.Ord, italic = true)
        c.isDigit() || c == '.' -> MSym(c.toString(), SymClass.Ord)
        c == '+' -> MSym("+", SymClass.Bin)
        c == '-' -> MSym("−", SymClass.Bin)
        c == '*' -> MSym("⋅", SymClass.Bin)
        c == '/' -> MSym("/", SymClass.Ord)
        c == '=' -> MSym("=", SymClass.Rel)
        c == '<' -> MSym("<", SymClass.Rel)
        c == '>' -> MSym(">", SymClass.Rel)
        c == '(' || c == '[' -> MSym(c.toString(), SymClass.Open)
        c == ')' || c == ']' -> MSym(c.toString(), SymClass.Close)
        c == ',' || c == ';' -> MSym(c.toString(), SymClass.Punct)
        c == '!' || c == '?' || c == ':' || c == '|' -> MSym(c.toString(), SymClass.Ord)
        c == '~' -> MSpace(0.35f)
        else -> MSym(c.toString(), SymClass.Ord)
    }

    private fun parseCommand(name: String): MathNode? = when (name) {
        "" -> null
        // -- 结构 --------------------------------------------------------
        "frac", "dfrac", "tfrac" -> MFrac(parseArg(), parseArg())
        "binom" -> MFence("(", ")", MFrac(parseArg(), parseArg(), bar = false))
        "sqrt" -> {
            val index = readOptionalRaw()?.let { LatexParser(it).parse() }
            MSqrt(index, parseArg())
        }
        "vec", "hat", "widehat", "bar", "overline", "dot", "ddot", "tilde", "widetilde", "overrightarrow" ->
            MAccent(if (name == "widehat") "hat" else if (name == "widetilde") "tilde" else if (name == "overline") "bar" else if (name == "overrightarrow") "vec" else name, parseArg())
        "underline" -> MOverUnder(parseArg(), null, MSym("‾"))
        "overset" -> { val over = parseArg(); MOverUnder(parseArg(), over, null) }
        "underset" -> { val under = parseArg(); MOverUnder(parseArg(), null, under) }
        "stackrel" -> { val over = parseArg(); MOverUnder(parseArg(), over, null) }
        "xrightarrow" -> {
            val below = readOptionalRaw()?.let { LatexParser(it).parse() }
            val above = if (peek() == '{') LatexParser(readRawGroup()).parse() else null
            MLabeledArrow("→", above, below)
        }
        "xleftarrow" -> {
            val below = readOptionalRaw()?.let { LatexParser(it).parse() }
            val above = if (peek() == '{') LatexParser(readRawGroup()).parse() else null
            MLabeledArrow("←", above, below)
        }
        "left" -> {
            val leftDelim = readDelimToken()
            val body = MRow(parseNodes(stopCommands = setOf("right")))
            skipSpaces()
            if (pos < src.length && src[pos] == '\\' && src.startsWith("\\right", pos)) {
                pos += "\\right".length
                val rightDelim = readDelimToken()
                MFence(leftDelim.ifEmpty { null }, rightDelim.ifEmpty { null }, body)
            } else MFence(leftDelim.ifEmpty { null }, null, body)
        }
        "right" -> null // 不配对的 \right：忽略
        "begin" -> parseEnvironment(readRawGroup())
        // -- 文本与字体 ----------------------------------------------------
        "text", "textrm", "textnormal", "mathrm", "operatorname" ->
            MSym(readRawGroup(), if (name == "operatorname") SymClass.Func else SymClass.Ord)
        "textbf", "mathbf", "bm", "boldsymbol" -> boldify(parseArg())
        "mathit", "textit" -> parseArg()
        "mathbb" -> {
            val raw = readRawGroup().trim()
            MSym(raw.map { BLACKBOARD[it] ?: it.toString() }.joinToString(""), SymClass.Ord)
        }
        "mathcal", "mathscr", "mathfrak" -> parseArg()
        "ce" -> parseChemistry(readRawGroup())
        "pu" -> MSym(readRawGroup(), SymClass.Ord)
        // -- 有机结构 ------------------------------------------------------
        "benzene" -> MChemRing(6, aromatic = true)
        "cyclohexane" -> MChemRing(6, aromatic = false)
        "ring" -> MChemRing(readRawGroup().trim().toIntOrNull()?.coerceIn(3, 12) ?: 6, aromatic = false)
        "chemfig" -> ChemfigParser(readRawGroup()).parse()
        // -- 空白 ----------------------------------------------------------
        "," -> MSpace(0.17f)
        ";" -> MSpace(0.28f)
        ":" -> MSpace(0.22f)
        "!" -> MSpace(-0.17f)
        " " -> MSpace(0.35f)
        "quad" -> MSpace(1f)
        "qquad" -> MSpace(2f)
        // -- 转义字符 ------------------------------------------------------
        "{" -> MSym("{", SymClass.Open)
        "}" -> MSym("}", SymClass.Close)
        "%" -> MSym("%")
        "&" -> MSym("&")
        "#" -> MSym("#")
        "$" -> MSym("$")
        "_" -> MSym("_")
        "|" -> MSym("‖")
        else -> {
            GREEK[name]?.let { return MSym(it, SymClass.Ord, italic = name.first().isLowerCase()) }
            BIN_SYMBOLS[name]?.let { return MSym(it, SymClass.Bin) }
            REL_SYMBOLS[name]?.let { return MSym(it, SymClass.Rel) }
            ORD_SYMBOLS[name]?.let { return MSym(it, SymClass.Ord) }
            BIG_OPS[name]?.let { return MBigOp(it, textOp = false, sub = null, sup = null) }
            when (name) {
                in FUNCTIONS -> MSym(name, SymClass.Func)
                "lim", "limsup", "liminf" -> MBigOp(name.replace("limsup", "lim sup").replace("liminf", "lim inf"), textOp = true, sub = null, sup = null)
                "langle" -> MSym("⟨", SymClass.Open)
                "rangle" -> MSym("⟩", SymClass.Close)
                "lceil" -> MSym("⌈", SymClass.Open)
                "rceil" -> MSym("⌉", SymClass.Close)
                "lfloor" -> MSym("⌊", SymClass.Open)
                "rfloor" -> MSym("⌋", SymClass.Close)
                "displaystyle", "textstyle", "scriptstyle", "limits", "nolimits", "left.", "right." -> null
                else -> MSym("\\$name", SymClass.Ord, error = true)
            }
        }
    }

    private fun boldify(node: MathNode): MathNode = when (node) {
        is MSym -> node.copy(bold = true)
        is MRow -> MRow(node.children.map { boldify(it) })
        else -> node
    }

    /** \left / \right 之后的定界符 token。 */
    private fun readDelimToken(): String {
        skipSpaces()
        val c = peek() ?: return ""
        if (c == '\\') {
            val name = readCommandName()
            return DELIMS[name] ?: DELIMS["\\$name"] ?: ""
        }
        pos++
        return DELIMS[c.toString()] ?: c.toString()
    }

    private fun parseEnvironment(env: String): MathNode {
        val endMark = "\\end{$env}"
        val start = pos
        var depth = 0
        var bodyEnd = -1
        var scan = pos
        while (scan < src.length) {
            if (src.startsWith("\\begin{", scan)) depth++
            if (src.startsWith("\\end{", scan)) {
                if (depth == 0 && src.startsWith(endMark, scan)) { bodyEnd = scan; break }
                depth--
            }
            scan++
        }
        if (bodyEnd < 0) throw LatexParseException("missing \\end{$env}")
        var body = src.substring(start, bodyEnd)
        pos = bodyEnd + endMark.length
        // array 环境的列格式参数 {ccc} 直接丢弃
        if (env == "array" && body.trimStart().startsWith("{")) {
            body = body.trimStart().substringAfter('}')
        }
        val rows = splitTopLevel(body, "\\\\").map { row ->
            splitTopLevel(row, "&").map { cell -> LatexParser(cell.trim()).parse() }
        }.filter { row -> row.size > 1 || row.firstOrNull()?.let { it !is MRow || it.children.isNotEmpty() } == true }
        return when (env) {
            "pmatrix" -> MMatrix(rows, "(", ")", 'c')
            "bmatrix" -> MMatrix(rows, "[", "]", 'c')
            "Bmatrix" -> MMatrix(rows, "{", "}", 'c')
            "vmatrix" -> MMatrix(rows, "|", "|", 'c')
            "Vmatrix" -> MMatrix(rows, "‖", "‖", 'c')
            "cases" -> MMatrix(rows, "{", null, 'l')
            "aligned", "align", "align*", "alignat" -> MMatrix(rows, null, null, 'a')
            else -> MMatrix(rows, null, null, 'c') // matrix / gathered / array …
        }
    }

    /** 按分隔符拆分，忽略花括号 / \left\right / 环境嵌套内的分隔符。 */
    private fun splitTopLevel(text: String, sep: String): List<String> {
        val parts = mutableListOf<String>()
        var depth = 0
        var start = 0
        var i = 0
        while (i < text.length) {
            when {
                text[i] == '{' -> depth++
                text[i] == '}' -> depth--
                text.startsWith("\\left", i) -> depth++
                text.startsWith("\\right", i) -> depth--
                text.startsWith("\\begin", i) -> depth++
                text.startsWith("\\end", i) -> depth--
                depth == 0 && text.startsWith(sep, i) && !(sep == "\\\\" && text.getOrNull(i + 2)?.isLetter() == true) -> {
                    parts += text.substring(start, i)
                    i += sep.length
                    start = i
                    continue
                }
            }
            i++
        }
        parts += text.substring(start)
        return parts
    }

    // -- mhchem 风格化学式 ---------------------------------------------------

    private fun parseChemistry(raw: String): MathNode {
        val nodes = mutableListOf<MathNode>()
        var i = 0
        while (i < raw.length) {
            val c = raw[i]
            when {
                c.isWhitespace() -> { i++ }
                raw.startsWith("<=>", i) -> { nodes += MSym("⇌", SymClass.Rel); i += 3 }
                raw.startsWith("<->", i) -> { nodes += MSym("↔", SymClass.Rel); i += 3 }
                raw.startsWith("->", i) -> {
                    i += 2
                    // ->[条件] 支持反应条件写在箭头上方，如 ->[\Delta] / ->[点燃]
                    var above: MathNode? = null
                    if (raw.getOrNull(i) == '[') {
                        val end = raw.indexOf(']', i)
                        if (end > 0) {
                            above = LatexParser(raw.substring(i + 1, end)).parse()
                            i = end + 1
                        }
                    }
                    nodes += if (above != null) MLabeledArrow("→", above, null) else MSym("→", SymClass.Rel)
                }
                raw.startsWith("<-", i) -> { nodes += MSym("←", SymClass.Rel); i += 2 }
                c == '+' -> { nodes += MSym("+", SymClass.Bin); i++ }
                c == '=' -> { nodes += MSym("=", SymClass.Rel); i++ }
                c == 'v' && (i + 1 >= raw.length || raw[i + 1].isWhitespace()) -> { nodes += MSym("↓"); i++ }
                c == '^' && (i + 1 >= raw.length || raw[i + 1].isWhitespace()) -> { nodes += MSym("↑"); i++ }
                c == '$' -> {
                    // $...$ 内嵌普通数学
                    val end = raw.indexOf('$', i + 1)
                    if (end > 0) { nodes += LatexParser(raw.substring(i + 1, end)).parse(); i = end + 1 } else i++
                }
                c == '*' && raw.getOrNull(i + 1)?.isDigit() == true && run {
                    var j = i + 1
                    while (j < raw.length && raw[j].isDigit()) j++
                    raw.getOrNull(j) == '('
                } -> {
                    // chemfig 风格环 *6(=-=-=)：截取到配对右括号，交给结构式解析器
                    var j = i + 1
                    while (j < raw.length && raw[j].isDigit()) j++
                    var depth = 0
                    var end = -1
                    var k = j
                    while (k < raw.length) {
                        if (raw[k] == '(') depth++
                        if (raw[k] == ')') { depth--; if (depth == 0) { end = k; break } }
                        k++
                    }
                    if (end > 0) {
                        nodes += ChemfigParser(raw.substring(i, end + 1)).parse()
                        i = end + 1
                    } else { nodes += MSym("·", SymClass.Bin); i++ }
                }
                c == '\\' -> {
                    // 化学式里也允许 LaTeX 命令（\Delta、\text 等）
                    val command = readChemCommand(raw, i)
                    nodes += LatexParser(command).parse()
                    i += command.length
                }
                c.isDigit() && (nodes.isEmpty() || lastIsBoundary(nodes)) -> {
                    // 化学计量数：直立正常大小
                    val start = i
                    while (i < raw.length && (raw[i].isDigit() || raw[i] == '.' || raw[i] == '/')) i++
                    nodes += MSym(raw.substring(start, i), SymClass.Ord)
                }
                else -> {
                    // 一段分子式：字母直立，字母后的数字转下标，^ 后为电荷
                    val (node, next) = parseChemFormula(raw, i)
                    if (next == i) {
                        // 分子式解析器没消费任何字符（如孤立的 - 号）：按普通符号吞掉，防死循环
                        nodes += MSym(raw[i].toString(), SymClass.Ord)
                        i++
                    } else {
                        nodes += node
                        i = next
                    }
                }
            }
        }
        return MRow(nodes)
    }

    private fun readChemCommand(raw: String, at: Int): String {
        var end = at + 1
        while (end < raw.length && raw[end].isLetter()) end++
        // 带一个花括号参数的命令整体交给子解析器
        if (end < raw.length && raw[end] == '{') {
            var depth = 0
            while (end < raw.length) {
                if (raw[end] == '{') depth++
                if (raw[end] == '}') { depth--; if (depth == 0) { end++; break } }
                end++
            }
        }
        return raw.substring(at, end)
    }

    private fun lastIsBoundary(nodes: List<MathNode>): Boolean {
        val last = nodes.lastOrNull() ?: return true
        return last is MSym && (last.cls == SymClass.Bin || last.cls == SymClass.Rel) || last is MLabeledArrow
    }

    private fun parseChemFormula(raw: String, from: Int): Pair<MathNode, Int> {
        val parts = mutableListOf<MathNode>()
        var i = from
        while (i < raw.length) {
            val c = raw[i]
            when {
                c.isLetter() -> { parts += MSym(c.toString(), SymClass.Ord); i++ }
                c == '(' || c == ')' || c == '[' || c == ']' -> {
                    parts += MSym(c.toString(), if (c == '(' || c == '[') SymClass.Open else SymClass.Close); i++
                }
                c == '*' || c == '·' -> { parts += MSym("·", SymClass.Bin); i++ }
                // 有机结构式的化学键：CH3-CH2-OH 单键、CH2=CH2 双键、HC#CH 三键。
                // 只有紧跟原子/括号（无空格）时才按键处理，空格分隔的 = 仍是反应方程式等号。
                c == '-' && parts.isNotEmpty() && raw.getOrNull(i + 1)?.let { it.isLetter() || it == '(' } == true -> {
                    parts += MSym("−", SymClass.Ord); i++
                }
                c == '=' && parts.isNotEmpty() && raw.getOrNull(i + 1)?.let { it.isLetter() || it == '(' } == true -> {
                    parts += MSym("=", SymClass.Ord); i++
                }
                c == '#' && parts.isNotEmpty() && raw.getOrNull(i + 1)?.let { it.isLetter() || it == '(' } == true -> {
                    parts += MSym("≡", SymClass.Ord); i++
                }
                c.isDigit() -> {
                    val start = i
                    while (i < raw.length && raw[i].isDigit()) i++
                    val digits = raw.substring(start, i)
                    val base = parts.lastOrNull()
                    if (base is MSym && base.cls == SymClass.Bin) {
                        // 水合物点后的数字是系数（CuSO4*5H2O 的 5），不是下标
                        parts += MSym(digits, SymClass.Ord)
                    } else {
                        parts += MScript(parts.removeLastOrNull() ?: MRow(emptyList()), MSym(digits), null)
                    }
                }
                c == '^' -> {
                    i++
                    val start = i
                    if (raw.getOrNull(i) == '{') {
                        var depth = 0
                        while (i < raw.length) {
                            if (raw[i] == '{') depth++
                            if (raw[i] == '}') { depth--; if (depth == 0) { i++; break } }
                            i++
                        }
                        val charge = raw.substring(start + 1, i - 1)
                        val base = parts.removeLastOrNull() ?: MRow(emptyList())
                        parts += MScript(base, null, MSym(charge.replace('-', '−')))
                    } else {
                        while (i < raw.length && (raw[i].isDigit() || raw[i] == '+' || raw[i] == '-')) i++
                        val charge = raw.substring(start, i)
                        val base = parts.removeLastOrNull() ?: MRow(emptyList())
                        if (charge.isNotEmpty()) parts += MScript(base, null, MSym(charge.replace('-', '−'))) else parts += base
                    }
                }
                else -> break
            }
        }
        return MRow(parts) to i
    }
}

// ---------------------------------------------------------------------------
// chemfig-lite：键线式结构解析（海龟作图）
// ---------------------------------------------------------------------------

/**
 * chemfig 语法子集 → 原子/键图。
 *
 * 支持：原子团标签（CH_3 / OH / Cl，数字自动下标）、键 `-` `=` `~`（单/双/三键）、
 * 键方向 `[:30]`（绝对角度）与 `[n]`（n×45°）、支链 `(...)`、环 `*n(...)`
 * （n 边正多边形，内容里的 `=` 画成朝环心偏移的凯库勒双键，缺省补单键闭环）。
 * 未指定方向的链按 ±30° 锯齿延伸，与教科书键线式一致。
 */
private class ChemfigParser(private val src: String) {
    private val atoms = mutableListOf<CfAtom>()
    private val bonds = mutableListOf<CfBond>()
    private var pos = 0
    private var zigUp = true

    fun parse(): MChemStruct {
        val first = readLabel()
        atoms += CfAtom(0f, 0f, first)
        chain(0)
        if (atoms.size == 1 && atoms[0].label == null && bonds.isEmpty()) {
            throw LatexParseException("empty chemfig")
        }
        return MChemStruct(atoms, bonds)
    }

    private fun peek(): Char? = src.getOrNull(pos)

    /** 一段主链：从 [from] 原子出发，处理 键/支链/环 直到串结束或遇到未配对的 ')'。 */
    private fun chain(from: Int) {
        var current = from
        while (pos < src.length) {
            when (val c = peek()) {
                ' ' -> pos++
                ')' -> return
                '(' -> {
                    pos++
                    val savedZig = zigUp
                    chain(current)
                    zigUp = savedZig
                    if (peek() == ')') pos++
                }
                '*' -> current = ring(current)
                '-', '=', '~' -> {
                    pos++
                    val order = if (c == '=') 2 else if (c == '~') 3 else 1
                    val angle = readAngle() ?: run {
                        val a = if (zigUp) 30f else -30f
                        zigUp = !zigUp
                        a
                    }
                    val label = readLabel()
                    val rad = Math.toRadians(angle.toDouble())
                    val cosA = kotlin.math.abs(kotlin.math.cos(rad)).toFloat()
                    val sinA = kotlin.math.abs(kotlin.math.sin(rad)).toFloat()
                    // 键长按两端标签沿键方向的半宽自适应加长：
                    // CH3-COOH 这类宽标签若仍用固定单位键长会相互压盖
                    fun halfExtent(text: String?): Float =
                        if (text == null) 0f else .17f * text.length * cosA + .32f * sinA
                    val step = max(1f, halfExtent(atoms[current].label) + halfExtent(label) + .55f)
                    val ax = atoms[current].x
                    val ay = atoms[current].y
                    val nx = ax + step * kotlin.math.cos(rad).toFloat()
                    val ny = ay - step * kotlin.math.sin(rad).toFloat() // 屏幕 y 向下，正角度朝上
                    atoms += CfAtom(nx, ny, label)
                    bonds += CfBond(current, atoms.lastIndex, order)
                    current = atoms.lastIndex
                }
                else -> {
                    // 主链中途出现裸标签（少见）：贴到当前原子上
                    val label = readLabel()
                    if (label == null) { pos++ } else {
                        atoms[current] = atoms[current].copy(label = label)
                    }
                }
            }
        }
    }

    /** `[:30]` 绝对角度 / `[2]` 2×45°；无方向返回 null。 */
    private fun readAngle(): Float? {
        if (peek() != '[') return null
        val end = src.indexOf(']', pos)
        if (end < 0) throw LatexParseException("missing ']'")
        val body = src.substring(pos + 1, end).trim()
        pos = end + 1
        return when {
            body.startsWith(":") -> body.drop(1).toFloatOrNull() ?: 0f
            else -> (body.toFloatOrNull() ?: 0f) * 45f
        }
    }

    /** 原子团标签：字母 + 数字/下划线（CH_3 → CH3，数字排版时自动下标）。 */
    private fun readLabel(): String? {
        val start = pos
        val sb = StringBuilder()
        while (pos < src.length) {
            val c = src[pos]
            if (c.isLetter() || (sb.isNotEmpty() && (c.isDigit() || c == '_'))) {
                if (c != '_') sb.append(c)
                pos++
            } else break
        }
        return if (sb.isEmpty()) { pos = start; null } else sb.toString()
    }

    /** 环 `*n(...)`：以当前原子为第一个顶点画正 n 边形，内容给出各边键型与顶点标签。 */
    private fun ring(startAtom: Int): Int {
        pos++ // '*'
        val sides = StringBuilder()
        while (peek()?.isDigit() == true) { sides.append(src[pos]); pos++ }
        val n = sides.toString().toIntOrNull()?.coerceIn(3, 12) ?: 6
        if (peek() != '(') throw LatexParseException("ring needs '('")
        pos++

        // 顶点：从当前原子出发，第一条边取 -60°（n=6 时）向下延伸，逐边转 360/n
        var angle = -(90f - 180f / n)
        val vertexIds = mutableListOf(startAtom)
        var cx = atoms[startAtom].x
        var cy = atoms[startAtom].y
        val positions = mutableListOf(cx to cy)
        var vx = cx
        var vy = cy
        repeat(n - 1) {
            val rad = Math.toRadians(angle.toDouble())
            vx += kotlin.math.cos(rad).toFloat()
            vy -= kotlin.math.sin(rad).toFloat()
            positions += vx to vy
            angle += 360f / n
        }
        val ringCx = positions.map { it.first }.average().toFloat()
        val ringCy = positions.map { it.second }.average().toFloat()

        // 解析环内容：键序列 + 顶点标签 + 支链
        var edge = 0
        val orders = IntArray(n) { 1 }
        var vertexCursor = 0
        while (pos < src.length && peek() != ')') {
            when (val c = peek()) {
                '-', '=', '~' -> {
                    if (edge < n) orders[edge] = if (c == '=') 2 else if (c == '~') 3 else 1
                    edge++
                    vertexCursor = edge
                    pos++
                    // 环内边不支持方向参数，跳过误写的 [..]
                    if (peek() == '[') { val end = src.indexOf(']', pos); if (end > 0) pos = end + 1 }
                }
                '(' -> {
                    // 环顶点上的支链：先确保顶点已实体化，再从它长出去
                    val atVertex = ensureRingVertex(vertexIds, positions, vertexCursor.coerceAtMost(n - 1))
                    pos++
                    val savedZig = zigUp
                    chain(atVertex)
                    zigUp = savedZig
                    if (peek() == ')') pos++
                }
                ' ' -> pos++
                else -> {
                    val label = readLabel()
                    if (label == null) { pos++ } else {
                        val idx = ensureRingVertex(vertexIds, positions, vertexCursor.coerceAtMost(n - 1))
                        atoms[idx] = atoms[idx].copy(label = label)
                    }
                }
            }
        }
        if (peek() == ')') pos++

        // 实体化全部顶点并连边（最后一条边回到起点闭环）
        for (k in 0 until n) ensureRingVertex(vertexIds, positions, k)
        for (k in 0 until n) {
            val a = vertexIds[k]
            val b = vertexIds[(k + 1) % n]
            bonds += CfBond(a, b, orders[k], ringCx, ringCy)
        }
        return startAtom
    }

    private fun ensureRingVertex(ids: MutableList<Int>, positions: List<Pair<Float, Float>>, k: Int): Int {
        while (ids.size <= k) {
            val (x, y) = positions[ids.size]
            atoms += CfAtom(x, y, null)
            ids += atoms.lastIndex
        }
        return ids[k]
    }
}

// ---------------------------------------------------------------------------
// 排版：TeX 盒式模型
// ---------------------------------------------------------------------------

/** 一个已排版的盒子：宽度、基线以上/以下高度，以及绘制回调（传入左端 x 与基线 y）。 */
internal class MathBox(
    val width: Float,
    val ascent: Float,
    val descent: Float,
    val render: DrawScope.(x: Float, baseline: Float) -> Unit,
) {
    val height: Float get() = ascent + descent
}

private data class MStyle(
    val sizePx: Float,
    val level: Int,
    val color: Color,
    val errorColor: Color,
    val display: Boolean,
) {
    fun script() = copy(sizePx = max(sizePx * .7f, 9f), level = level + 1, display = false)
    fun smaller(factor: Float) = copy(sizePx = max(sizePx * factor, 9f), level = level + 1)
    /** 数学轴：分数线、定界符的垂直中心，位于基线上方约 0.26em。 */
    val axis: Float get() = sizePx * .26f
    val rule: Float get() = max(1.1f, sizePx * .05f)
}

private class MathLayouter(private val measurer: TextMeasurer, private val density: Density) {

    fun layout(node: MathNode, st: MStyle): MathBox = when (node) {
        is MRow -> layoutRow(node.children, st)
        is MSym -> layoutSym(node, st)
        is MSpace -> MathBox(node.em * st.sizePx, 0f, 0f) { _, _ -> }
        is MFrac -> layoutFrac(node, st)
        is MScript -> layoutScript(node, st)
        is MSqrt -> layoutSqrt(node, st)
        is MAccent -> layoutAccent(node, st)
        is MFence -> layoutFence(node, st)
        is MBigOp -> layoutBigOp(node, st)
        is MLabeledArrow -> layoutLabeledArrow(node, st)
        is MOverUnder -> layoutOverUnder(node, st)
        is MMatrix -> layoutMatrix(node, st)
        is MChemRing -> layoutChemRing(node, st)
        is MChemStruct -> layoutChemStruct(node, st)
    }

    /** chemfig-lite 键线式：原子标签用化学式排版，键段带标签避让与双/三键平行线。 */
    private fun layoutChemStruct(node: MChemStruct, st: MStyle): MathBox {
        val unit = st.sizePx * 1.3f
        val labelStyle = st.smaller(.82f)
        val labelBoxes = HashMap<Int, MathBox>()
        node.atoms.forEachIndexed { index, atom ->
            val label = atom.label ?: return@forEachIndexed
            val parsed = runCatching { LatexParser("\\ce{$label}").parse() }.getOrNull() ?: MSym(label)
            labelBoxes[index] = layout(parsed, labelStyle)
        }
        // 单位坐标 → 像素；包围盒含标签外扩
        fun px(atom: CfAtom) = atom.x * unit
        fun py(atom: CfAtom) = atom.y * unit
        var minX = Float.MAX_VALUE; var maxX = -Float.MAX_VALUE
        var minY = Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
        node.atoms.forEachIndexed { index, atom ->
            val halfW = labelBoxes[index]?.let { it.width / 2 } ?: 0f
            val halfH = labelBoxes[index]?.let { it.height / 2 } ?: 0f
            minX = min(minX, px(atom) - halfW); maxX = max(maxX, px(atom) + halfW)
            minY = min(minY, py(atom) - halfH); maxY = max(maxY, py(atom) + halfH)
        }
        if (minX > maxX) return MathBox(0f, 0f, 0f) { _, _ -> }
        val pad = st.sizePx * .12f
        val width = maxX - minX + pad * 2
        val height = maxY - minY + pad * 2
        val ascent = height / 2 + st.axis
        return MathBox(width, ascent, height - ascent) { x, baseline ->
            val originX = x + pad - minX
            val originY = baseline - ascent + pad - minY
            node.bonds.forEach { bond ->
                val a = node.atoms[bond.a]
                val b = node.atoms[bond.b]
                var x1 = originX + px(a); var y1 = originY + py(a)
                var x2 = originX + px(b); var y2 = originY + py(b)
                val dx = x2 - x1; val dy = y2 - y1
                val len = kotlin.math.hypot(dx, dy)
                if (len < 1f) return@forEach
                val ux = dx / len; val uy = dy / len
                // 有标签的端点：键从标签边缘开始，留出呼吸感
                labelBoxes[bond.a]?.let { box ->
                    val gap = min(len * .38f, max(box.width, box.height) / 2 + st.sizePx * .12f)
                    x1 += ux * gap; y1 += uy * gap
                }
                labelBoxes[bond.b]?.let { box ->
                    val gap = min(len * .38f, max(box.width, box.height) / 2 + st.sizePx * .12f)
                    x2 -= ux * gap; y2 -= uy * gap
                }
                val rule = st.rule
                fun line(offset: Float, shrink: Float) {
                    // 法向偏移；环内双键的第二条线朝环心偏移并两端内缩
                    val nxDir: Float; val nyDir: Float
                    if (!bond.ringCx.isNaN() && offset != 0f) {
                        val mx = (x1 + x2) / 2; val my = (y1 + y2) / 2
                        val cxPx = originX + bond.ringCx * unit; val cyPx = originY + bond.ringCy * unit
                        val toC = kotlin.math.hypot(cxPx - mx, cyPx - my).coerceAtLeast(.001f)
                        nxDir = (cxPx - mx) / toC; nyDir = (cyPx - my) / toC
                    } else {
                        nxDir = -uy; nyDir = ux
                    }
                    val off = kotlin.math.abs(offset)
                    val sign = if (offset >= 0f) 1f else -1f
                    drawLine(
                        st.color,
                        Offset(x1 + ux * shrink + nxDir * off * sign, y1 + uy * shrink + nyDir * off * sign),
                        Offset(x2 - ux * shrink + nxDir * off * sign, y2 - uy * shrink + nyDir * off * sign),
                        strokeWidth = rule,
                        cap = StrokeCap.Round,
                    )
                }
                when (bond.order) {
                    2 -> if (!bond.ringCx.isNaN()) {
                        line(0f, 0f)
                        line(st.sizePx * .18f, len * .16f)
                    } else {
                        line(st.sizePx * .09f, 0f)
                        line(-st.sizePx * .09f, 0f)
                    }
                    3 -> { line(0f, 0f); line(st.sizePx * .16f, 0f); line(-st.sizePx * .16f, 0f) }
                    else -> line(0f, 0f)
                }
            }
            node.atoms.forEachIndexed { index, atom ->
                val box = labelBoxes[index] ?: return@forEachIndexed
                box.render(
                    this,
                    originX + px(atom) - box.width / 2,
                    originY + py(atom) + (box.ascent - box.height / 2),
                )
            }
        }
    }

    /** 环状骨架：顶点朝上的正多边形；芳香环（苯环）加内切圆。 */
    private fun layoutChemRing(node: MChemRing, st: MStyle): MathBox {
        val radius = st.sizePx * 1.05f
        val pad = st.rule
        val width = radius * 2 + pad * 2
        return MathBox(width, radius + st.axis + pad, radius - st.axis + pad) { x, baseline ->
            val cx = x + width / 2
            val cy = baseline - st.axis
            val path = Path()
            for (k in 0 until node.sides) {
                val angle = (-PI / 2 + 2 * PI * k / node.sides).toFloat()
                val px = cx + radius * kotlin.math.cos(angle)
                val py = cy + radius * kotlin.math.sin(angle)
                if (k == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            path.close()
            drawPath(path, st.color, style = Stroke(width = st.rule, cap = StrokeCap.Round))
            if (node.aromatic) {
                drawCircle(st.color, radius * .58f, Offset(cx, cy), style = Stroke(width = st.rule))
            }
        }
    }

    private fun text(s: String, st: MStyle, italic: Boolean = false, bold: Boolean = false, scale: Float = 1f, error: Boolean = false): MathBox {
        val style = TextStyle(
            color = if (error) st.errorColor else st.color,
            fontSize = with(density) { (st.sizePx * scale).toSp() },
            fontFamily = FontFamily.Serif,
            fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
            fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
        )
        val result = measurer.measure(AnnotatedString(s), style)
        val ascent = result.firstBaseline
        val descent = result.size.height - result.firstBaseline
        return MathBox(result.size.width.toFloat(), ascent, descent) { x, baseline ->
            drawText(result, topLeft = Offset(x, baseline - ascent))
        }
    }

    private fun classOf(node: MathNode): SymClass = when (node) {
        is MSym -> node.cls
        is MScript -> classOf(node.base)
        is MBigOp -> SymClass.Func
        is MLabeledArrow -> SymClass.Rel
        is MFence -> SymClass.Ord
        else -> SymClass.Ord
    }

    private fun layoutRow(children: List<MathNode>, st: MStyle): MathBox {
        if (children.isEmpty()) return MathBox(0f, 0f, 0f) { _, _ -> }
        val boxes = children.map { layout(it, st) }
        val gaps = FloatArray(children.size)
        for (i in 1 until children.size) {
            val prev = classOf(children[i - 1])
            val cur = classOf(children[i])
            val em = st.sizePx
            gaps[i] = when {
                prev == SymClass.Bin || cur == SymClass.Bin -> em * .2f
                prev == SymClass.Rel || cur == SymClass.Rel -> em * .26f
                prev == SymClass.Punct -> em * .18f
                prev == SymClass.Func && cur != SymClass.Open && cur != SymClass.Punct -> em * .16f
                cur == SymClass.Func -> em * .14f
                else -> 0f
            }
        }
        val width = boxes.mapIndexed { i, b -> b.width + gaps[i] }.sum()
        val ascent = boxes.maxOf { it.ascent }
        val descent = boxes.maxOf { it.descent }
        return MathBox(width, ascent, descent) { x, baseline ->
            var cursor = x
            boxes.forEachIndexed { i, box ->
                cursor += gaps[i]
                box.render(this, cursor, baseline)
                cursor += box.width
            }
        }
    }

    private fun layoutSym(node: MSym, st: MStyle): MathBox {
        // 函数名（sin/log…）与化学式用直立体；变量用衬线斜体，贴近 LaTeX 观感
        val italic = node.italic && node.cls != SymClass.Func
        return text(node.text, st, italic = italic, bold = node.bold, error = node.error)
    }

    private fun layoutFrac(node: MFrac, st: MStyle): MathBox {
        val inner = if (st.level == 0) st.smaller(.92f) else st.smaller(.8f)
        val num = layout(node.num, inner)
        val den = layout(node.den, inner)
        val pad = st.sizePx * .12f
        val gap = st.sizePx * .14f
        val width = max(num.width, den.width) + pad * 2
        val barY = st.axis
        val ascent = barY + st.rule / 2 + gap + num.height
        val descent = -barY + st.rule / 2 + gap + den.height
        return MathBox(width, ascent, descent) { x, baseline ->
            val numX = x + (width - num.width) / 2
            val denX = x + (width - den.width) / 2
            num.render(this, numX, baseline - barY - st.rule / 2 - gap - num.descent)
            den.render(this, denX, baseline + (-barY + st.rule / 2 + gap + den.ascent))
            if (node.bar) drawLine(
                st.color,
                Offset(x + pad * .3f, baseline - barY),
                Offset(x + width - pad * .3f, baseline - barY),
                strokeWidth = st.rule,
                cap = StrokeCap.Round,
            )
        }
    }

    private fun layoutScript(node: MScript, st: MStyle): MathBox {
        val base = layout(node.base, st)
        val scriptStyle = st.script()
        val sup = node.sup?.let { layout(it, scriptStyle) }
        val sub = node.sub?.let { layout(it, scriptStyle) }
        val kern = st.sizePx * .04f
        val supShift = max(st.sizePx * .42f, base.ascent - st.sizePx * .18f)
        val subShift = max(st.sizePx * .18f, base.descent + st.sizePx * .1f)
        val width = base.width + kern + max(sup?.width ?: 0f, sub?.width ?: 0f)
        val ascent = max(base.ascent, if (sup != null) supShift + sup.ascent else 0f)
        val descent = max(base.descent, if (sub != null) subShift + sub.descent else 0f)
        return MathBox(width, ascent, descent) { x, baseline ->
            base.render(this, x, baseline)
            sup?.render(this, x + base.width + kern, baseline - supShift)
            sub?.render(this, x + base.width + kern, baseline + subShift)
        }
    }

    private fun layoutSqrt(node: MSqrt, st: MStyle): MathBox {
        val body = layout(node.body, st)
        val gap = st.sizePx * .12f
        val rule = st.rule
        val innerAscent = body.ascent + gap + rule
        val totalH = innerAscent + body.descent
        val radW = st.sizePx * .52f + totalH * .12f
        val index = node.index?.let { layout(it, st.smaller(.55f)) }
        val indexShift = index?.let { max(0f, it.width - radW * .42f) } ?: 0f
        val width = indexShift + radW + body.width + st.sizePx * .12f
        val ascent = max(innerAscent + st.sizePx * .06f, index?.let { innerAscent - totalH * .35f + it.height } ?: 0f)
        return MathBox(width, ascent, body.descent) { x, baseline ->
            val topY = baseline - innerAscent
            val bottomY = baseline + body.descent
            val x0 = x + indexShift
            val path = Path().apply {
                moveTo(x0, baseline - totalH * .28f)
                lineTo(x0 + radW * .32f, baseline - totalH * .34f)
                lineTo(x0 + radW * .58f, bottomY - rule / 2)
                lineTo(x0 + radW, topY + rule / 2)
                lineTo(x0 + radW + body.width + st.sizePx * .1f, topY + rule / 2)
            }
            drawPath(path, st.color, style = Stroke(width = rule, cap = StrokeCap.Round))
            body.render(this, x0 + radW, baseline)
            index?.render(this, x, baseline - innerAscent + totalH * .35f - index.descent)
        }
    }

    private fun layoutAccent(node: MAccent, st: MStyle): MathBox {
        val body = layout(node.body, st)
        val gap = st.sizePx * .12f
        val extra = st.sizePx * .3f
        val ascent = body.ascent + gap + extra
        val rule = max(1f, st.rule * .9f)
        return MathBox(body.width, ascent, body.descent) { x, baseline ->
            body.render(this, x, baseline)
            val top = baseline - body.ascent - gap
            val cx = x + body.width / 2
            val w = max(body.width * .8f, st.sizePx * .45f)
            when (node.kind) {
                "bar" -> drawLine(st.color, Offset(cx - w / 2, top - rule), Offset(cx + w / 2, top - rule), rule, StrokeCap.Round)
                "vec" -> {
                    val y = top - st.sizePx * .1f
                    drawLine(st.color, Offset(cx - w / 2, y), Offset(cx + w / 2, y), rule, StrokeCap.Round)
                    val head = st.sizePx * .16f
                    drawLine(st.color, Offset(cx + w / 2 - head, y - head * .7f), Offset(cx + w / 2, y), rule, StrokeCap.Round)
                    drawLine(st.color, Offset(cx + w / 2 - head, y + head * .7f), Offset(cx + w / 2, y), rule, StrokeCap.Round)
                }
                "hat" -> {
                    val h = st.sizePx * .2f
                    val y = top
                    val path = Path().apply {
                        moveTo(cx - w * .32f, y)
                        lineTo(cx, y - h)
                        lineTo(cx + w * .32f, y)
                    }
                    drawPath(path, st.color, style = Stroke(rule, cap = StrokeCap.Round))
                }
                "dot" -> drawCircle(st.color, st.sizePx * .06f, Offset(cx, top - st.sizePx * .08f))
                "ddot" -> {
                    drawCircle(st.color, st.sizePx * .055f, Offset(cx - st.sizePx * .12f, top - st.sizePx * .08f))
                    drawCircle(st.color, st.sizePx * .055f, Offset(cx + st.sizePx * .12f, top - st.sizePx * .08f))
                }
                "tilde" -> {
                    val h = st.sizePx * .12f
                    val y = top - h / 2
                    val path = Path().apply {
                        moveTo(cx - w * .38f, y + h * .4f)
                        cubicTo(cx - w * .18f, y - h, cx + w * .05f, y + h, cx + w * .38f, y - h * .4f)
                    }
                    drawPath(path, st.color, style = Stroke(rule, cap = StrokeCap.Round))
                }
            }
        }
    }

    private fun layoutFence(node: MFence, st: MStyle): MathBox {
        val body = layout(node.body, st)
        val half = max(body.ascent - st.axis, body.descent + st.axis)
        val targetH = max(2 * half + st.sizePx * .08f, st.sizePx)
        val left = node.left?.takeIf { it.isNotEmpty() }?.let { delimBox(it, targetH, st) }
        val right = node.right?.takeIf { it.isNotEmpty() }?.let { delimBox(it, targetH, st) }
        val width = (left?.width ?: 0f) + body.width + (right?.width ?: 0f)
        val ascent = max(body.ascent, st.axis + targetH / 2)
        val descent = max(body.descent, targetH / 2 - st.axis)
        return MathBox(width, ascent, descent) { x, baseline ->
            var cursor = x
            left?.let { it.render(this, cursor, baseline); cursor += it.width }
            body.render(this, cursor, baseline)
            cursor += body.width
            right?.render(this, cursor, baseline)
        }
    }

    /** 定界符按目标高度纵向拉伸绘制，垂直中心对齐数学轴。 */
    private fun delimBox(glyph: String, targetH: Float, st: MStyle): MathBox {
        val base = text(glyph, st)
        if (base.height <= 0f) return base
        val sy = max(1f, targetH / base.height)
        val sx = min(1f + (sy - 1f) * .22f, 1.35f)
        val width = base.width * sx + st.sizePx * .04f
        val ascent = st.axis + targetH / 2
        val descent = targetH / 2 - st.axis
        return MathBox(width, ascent, descent) { x, baseline ->
            val centerY = baseline - st.axis
            // 先把字形中心放到 (cx, centerY)，再围绕该点缩放
            val cx = x + width / 2
            val glyphCenterY = base.ascent - base.height / 2
            withTransform({ scale(sx, sy, Offset(cx, centerY)) }) {
                base.render(this, cx - base.width / 2, centerY + glyphCenterY)
            }
        }
    }

    private fun layoutBigOp(node: MBigOp, st: MStyle): MathBox {
        val opBox = if (node.textOp) text(node.glyph, st, italic = false)
        else text(node.glyph, st, scale = if (st.display) 1.45f else 1.15f)
        val scriptStyle = st.script()
        val sub = node.sub?.let { layout(it, scriptStyle) }
        val sup = node.sup?.let { layout(it, scriptStyle) }
        val sideLimits = node.glyph in SIDE_LIMIT_OPS || (!st.display && !node.textOp)
        if (sideLimits) {
            if (sub == null && sup == null) return opBox
            // 侧置上下限：以算符盒为基底的脚标布局
            val kern = st.sizePx * .04f
            val supShift = max(st.sizePx * .5f, opBox.ascent - st.sizePx * .18f)
            val subShift = max(st.sizePx * .26f, opBox.descent + st.sizePx * .12f)
            val width = opBox.width + kern + max(sup?.width ?: 0f, sub?.width ?: 0f)
            val ascent = max(opBox.ascent, if (sup != null) supShift + sup.ascent else 0f)
            val descent = max(opBox.descent, if (sub != null) subShift + sub.descent else 0f)
            return MathBox(width, ascent, descent) { x, baseline ->
                opBox.render(this, x, baseline)
                sup?.render(this, x + opBox.width + kern, baseline - supShift)
                sub?.render(this, x + opBox.width + kern, baseline + subShift)
            }
        }
        val gap = st.sizePx * .12f
        val width = maxOf(opBox.width, sub?.width ?: 0f, sup?.width ?: 0f)
        val ascent = opBox.ascent + (sup?.let { it.height + gap } ?: 0f)
        val descent = opBox.descent + (sub?.let { it.height + gap } ?: 0f)
        return MathBox(width, ascent, descent) { x, baseline ->
            opBox.render(this, x + (width - opBox.width) / 2, baseline)
            sup?.render(this, x + (width - sup.width) / 2, baseline - opBox.ascent - gap - sup.descent)
            sub?.render(this, x + (width - sub.width) / 2, baseline + opBox.descent + gap + sub.ascent)
        }
    }

    private fun layoutLabeledArrow(node: MLabeledArrow, st: MStyle): MathBox {
        val labelStyle = st.smaller(.72f)
        val above = node.above?.let { layout(it, labelStyle) }
        val below = node.below?.let { layout(it, labelStyle) }
        val minW = st.sizePx * 1.9f
        val width = maxOf(minW, (above?.width ?: 0f) + st.sizePx * .8f, (below?.width ?: 0f) + st.sizePx * .8f)
        val gap = st.sizePx * .14f
        val rule = st.rule
        val ascent = st.axis + rule + (above?.let { it.height + gap } ?: st.sizePx * .18f)
        val descent = -st.axis + rule + (below?.let { it.height + gap } ?: st.sizePx * .1f)
        return MathBox(width, ascent, max(descent, 0f)) { x, baseline ->
            val y = baseline - st.axis
            val x0 = x + st.sizePx * .08f
            val x1 = x + width - st.sizePx * .08f
            drawLine(st.color, Offset(x0, y), Offset(x1, y), rule, StrokeCap.Round)
            val head = st.sizePx * .22f
            if (node.glyph == "→") {
                drawLine(st.color, Offset(x1 - head, y - head * .62f), Offset(x1, y), rule, StrokeCap.Round)
                drawLine(st.color, Offset(x1 - head, y + head * .62f), Offset(x1, y), rule, StrokeCap.Round)
            } else {
                drawLine(st.color, Offset(x0 + head, y - head * .62f), Offset(x0, y), rule, StrokeCap.Round)
                drawLine(st.color, Offset(x0 + head, y + head * .62f), Offset(x0, y), rule, StrokeCap.Round)
            }
            above?.render(this, x + (width - above.width) / 2, y - rule - gap - above.descent)
            below?.render(this, x + (width - below.width) / 2, y + rule + gap + below.ascent)
        }
    }

    private fun layoutOverUnder(node: MOverUnder, st: MStyle): MathBox {
        val base = layout(node.base, st)
        val small = st.smaller(.72f)
        val over = node.over?.let { layout(it, small) }
        val under = node.under?.let { layout(it, small) }
        val gap = st.sizePx * .12f
        val width = maxOf(base.width, over?.width ?: 0f, under?.width ?: 0f)
        val ascent = base.ascent + (over?.let { it.height + gap } ?: 0f)
        val descent = base.descent + (under?.let { it.height + gap } ?: 0f)
        return MathBox(width, ascent, descent) { x, baseline ->
            base.render(this, x + (width - base.width) / 2, baseline)
            over?.render(this, x + (width - over.width) / 2, baseline - base.ascent - gap - over.descent)
            under?.render(this, x + (width - under.width) / 2, baseline + base.descent + gap + under.ascent)
        }
    }

    private fun layoutMatrix(node: MMatrix, st: MStyle): MathBox {
        if (node.rows.isEmpty()) return MathBox(0f, 0f, 0f) { _, _ -> }
        val cells = node.rows.map { row -> row.map { layout(it, st) } }
        val columnCount = cells.maxOf { it.size }
        val colWidths = FloatArray(columnCount)
        cells.forEach { row -> row.forEachIndexed { c, box -> colWidths[c] = max(colWidths[c], box.width) } }
        val rowAscents = cells.map { row -> row.maxOfOrNull { it.ascent } ?: 0f }
        val rowDescents = cells.map { row -> row.maxOfOrNull { it.descent } ?: 0f }
        val colGap = st.sizePx * (if (node.align == 'a') .3f else .85f)
        val rowGap = st.sizePx * .42f
        val innerWidth = colWidths.sum() + colGap * (columnCount - 1).coerceAtLeast(0)
        val totalH = rowAscents.zip(rowDescents).sumOf { (a, d) -> (a + d).toDouble() }.toFloat() + rowGap * (cells.size - 1)
        val innerAscent = totalH / 2 + st.axis
        val innerDescent = totalH / 2 - st.axis
        val bodyBox = MathBox(innerWidth, innerAscent, innerDescent) { x, baseline ->
            var y = baseline - innerAscent
            cells.forEachIndexed { r, row ->
                val rowBaseline = y + rowAscents[r]
                var cx = x
                row.forEachIndexed { c, box ->
                    val offset = when {
                        node.align == 'l' -> 0f
                        node.align == 'a' && c % 2 == 0 -> colWidths[c] - box.width // aligned：奇数列右对齐
                        node.align == 'a' -> 0f
                        else -> (colWidths[c] - box.width) / 2
                    }
                    box.render(this, cx + offset, rowBaseline)
                    cx += colWidths[c] + colGap
                }
                y += rowAscents[r] + rowDescents[r] + rowGap
            }
        }
        if (node.left == null && node.right == null) return bodyBox
        val half = max(bodyBox.ascent - st.axis, bodyBox.descent + st.axis)
        val targetH = 2 * half + st.sizePx * .1f
        val left = node.left?.let { delimBox(it, targetH, st) }
        val right = node.right?.let { delimBox(it, targetH, st) }
        val width = (left?.width ?: 0f) + bodyBox.width + (right?.width ?: 0f) + st.sizePx * .1f
        return MathBox(width, max(bodyBox.ascent, st.axis + targetH / 2), max(bodyBox.descent, targetH / 2 - st.axis)) { x, baseline ->
            var cursor = x
            left?.let { it.render(this, cursor, baseline); cursor += it.width + st.sizePx * .05f }
            bodyBox.render(this, cursor, baseline)
            cursor += bodyBox.width + st.sizePx * .05f
            right?.render(this, cursor, baseline)
        }
    }
}

// ---------------------------------------------------------------------------
// 对外 API
// ---------------------------------------------------------------------------

/** 解析并排版一段 LaTeX；解析失败时返回 null（调用方回退为纯文本）。 */
internal fun layoutFormula(
    measurer: TextMeasurer,
    density: Density,
    latex: String,
    sizePx: Float,
    color: Color,
    errorColor: Color,
    display: Boolean,
): MathBox? {
    if (latex.isBlank()) return null
    return runCatching {
        val node = LatexParser(latex.trim()).parse()
        MathLayouter(measurer, density).layout(node, MStyle(sizePx, 0, color, errorColor, display))
    }.getOrNull()
}

/**
 * 原生渲染一段 LaTeX 公式（替代原 KatexMath 的 WebView 方案）。
 * 颜色跟随 [LocalContentColor]，完全离线，尺寸即内容实际尺寸。
 */
@Composable
internal fun MathFormula(
    latex: String,
    modifier: Modifier = Modifier,
    block: Boolean = false,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = if (block) 18.sp else 15.sp,
) {
    val contentColor = if (color == Color.Unspecified) LocalContentColor.current else color
    val errorColor = MaterialTheme.colorScheme.error
    val measurer = rememberTextMeasurer(cacheSize = 64)
    val density = LocalDensity.current
    val sizePx = with(density) { fontSize.toPx() }
    val box = remember(latex, sizePx, contentColor, errorColor, block) {
        layoutFormula(measurer, density, latex, sizePx, contentColor, errorColor, display = block)
    }
    if (box == null) {
        // 解析失败或空串：退回等宽纯文本，保证内容永远可见
        Text(latex, modifier, color = contentColor, fontSize = fontSize, fontFamily = FontFamily.Monospace)
        return
    }
    val pad = sizePx * .08f
    val widthDp = with(density) { (box.width + pad * 2).toDp() }
    val heightDp = with(density) { (box.height + pad * 2).toDp() }
    Canvas(modifier.size(widthDp, heightDp)) {
        box.render(this, pad, pad + box.ascent)
    }
}
