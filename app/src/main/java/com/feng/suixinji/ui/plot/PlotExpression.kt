package com.feng.suixinji.ui.plot

import kotlin.math.*

/**
 * 表达式求值引擎 — 纯 Kotlin 实现，无外部依赖。
 *
 * 用于 [PlotSeriesType.Formula] 类型系列：用户输入公式如 `sin(x) + cos(2*x)`，
 * 引擎编译成 AST 后可对任意 x 值高效求值。
 *
 * 支持：
 * - 常量：`pi`、`e`
 * - 变量：默认 `x`（可自定义名称，如 `t`）
 * - 运算符：`+ - * / % ^`（`^` 为幂运算，右结合）
 * - 一元函数：`sin cos tan asin acos atan sinh cosh tanh`
 *             `exp ln log log10 log2 sqrt abs sign floor ceil round deg rad`
 * - 二元函数：`pow atan2 min max hypot mod logb`
 * - 括号、一元正负号
 *
 * 编译失败抛出 [PlotExpressionException]。
 *
 * 实现采用递归下降解析器（参考 LabPlot `src/backend/core/ExpressionParser` 的语义，
 * 但纯 Kotlin 重写，不依赖 GSL）。
 */
object PlotExpression {

    /** 编译表达式为可求值的单变量函数。 */
    fun compile(expression: String, variable: String = "x"): (Double) -> Double {
        val ast = Parser(Lexer(expression).tokenize()).parseExpression()
        return { x -> ast.evaluate(mapOf(variable to x)) }
    }

    /** 编译为双变量函数（如 x, t）。 */
    fun compile2(
        expression: String,
        var1: String = "x",
        var2: String = "t",
    ): (Double, Double) -> Double {
        val ast = Parser(Lexer(expression).tokenize()).parseExpression()
        return { x, t -> ast.evaluate(mapOf(var1 to x, var2 to t)) }
    }

    /** 在一组 x 值上批量求值。NaN 输入返回 NaN。 */
    fun evaluate(
        expression: String,
        xValues: DoubleArray,
        variable: String = "x",
    ): DoubleArray {
        val ast = Parser(Lexer(expression).tokenize()).parseExpression()
        return DoubleArray(xValues.size) { i ->
            val x = xValues[i]
            if (x.isNaN()) Double.NaN else ast.evaluate(mapOf(variable to x))
        }
    }

    /** 在 [xMin, xMax] 上等间距采样 [count] 个点求值。 */
    fun sample(
        expression: String,
        xMin: Double,
        xMax: Double,
        count: Int,
        variable: String = "x",
    ): DoubleArray {
        require(count > 0) { "采样数必须 > 0" }
        if (count == 1) return doubleArrayOf(compile(expression, variable)(xMin))
        val step = (xMax - xMin) / (count - 1)
        val fn = compile(expression, variable)
        return DoubleArray(count) { i -> fn(xMin + step * i) }
    }

    /** 校验表达式语法是否合法（不实际求值）。 */
    fun isValid(expression: String): Boolean = runCatching {
        Parser(Lexer(expression).tokenize()).parseExpression()
    }.isSuccess
}

class PlotExpressionException(message: String) : RuntimeException(message)

// ---------------------------------------------------------------------------
// 词法分析
// ---------------------------------------------------------------------------

private enum class TokenType {
    Number, Identifier, Plus, Minus, Star, Slash, Percent, Caret, LParen, RParen, Comma, EOF
}

private data class Token(val type: TokenType, val value: String, val pos: Int)

private class Lexer(private val input: String) {
    fun tokenize(): List<Token> {
        val tokens = mutableListOf<Token>()
        var i = 0
        while (i < input.length) {
            val c = input[i]
            when {
                c.isWhitespace() -> i++
                c.isLetter() || c == '_' -> {
                    val start = i
                    while (i < input.length && (input[i].isLetterOrDigit() || input[i] == '_')) i++
                    tokens += Token(TokenType.Identifier, input.substring(start, i), start)
                }
                c.isDigit() || (c == '.' && i + 1 < input.length && input[i + 1].isDigit()) -> {
                    val start = i
                    while (i < input.length) {
                        val ch = input[i]
                        if (ch.isDigit() || ch == '.') {
                            i++
                        } else if (ch == 'e' || ch == 'E') {
                            // 科学计数法：1e-5, 2.3E+10
                            if (i + 1 < input.length && (input[i + 1] == '+' || input[i + 1] == '-')) {
                                i += 2
                            } else if (i + 1 < input.length && input[i + 1].isDigit()) {
                                i++
                            } else break
                        } else break
                    }
                    tokens += Token(TokenType.Number, input.substring(start, i), start)
                }
                c == '+' -> { tokens += Token(TokenType.Plus, "+", i); i++ }
                c == '-' -> { tokens += Token(TokenType.Minus, "-", i); i++ }
                c == '*' -> { tokens += Token(TokenType.Star, "*", i); i++ }
                c == '/' -> { tokens += Token(TokenType.Slash, "/", i); i++ }
                c == '%' -> { tokens += Token(TokenType.Percent, "%", i); i++ }
                c == '^' -> { tokens += Token(TokenType.Caret, "^", i); i++ }
                c == '(' -> { tokens += Token(TokenType.LParen, "(", i); i++ }
                c == ')' -> { tokens += Token(TokenType.RParen, ")", i); i++ }
                c == ',' -> { tokens += Token(TokenType.Comma, ",", i); i++ }
                else -> throw PlotExpressionException("非法字符 '$c' 在位置 $i")
            }
        }
        tokens += Token(TokenType.EOF, "", i)
        return tokens
    }
}

// ---------------------------------------------------------------------------
// AST
// ---------------------------------------------------------------------------

private sealed interface Ast {
    fun evaluate(env: Map<String, Double>): Double
}

private data class NumNode(val value: Double) : Ast {
    override fun evaluate(env: Map<String, Double>) = value
}

private data class VarNode(val name: String) : Ast {
    override fun evaluate(env: Map<String, Double>): Double {
        return env[name] ?: throw PlotExpressionException("未定义变量: $name")
    }
}

private data class UnaryNode(val op: String, val operand: Ast) : Ast {
    override fun evaluate(env: Map<String, Double>): Double {
        val v = operand.evaluate(env)
        return when (op) {
            "-" -> -v
            "+" -> v
            else -> throw PlotExpressionException("未知一元运算符: $op")
        }
    }
}

private data class BinaryNode(val op: String, val left: Ast, val right: Ast) : Ast {
    override fun evaluate(env: Map<String, Double>): Double {
        val l = left.evaluate(env)
        val r = right.evaluate(env)
        return when (op) {
            "+" -> l + r
            "-" -> l - r
            "*" -> l * r
            "/" -> if (r == 0.0) Double.NaN else l / r
            "%" -> if (r == 0.0) Double.NaN else l % r
            "^" -> l.pow(r)
            else -> throw PlotExpressionException("未知运算符: $op")
        }
    }
}

private data class FuncNode(val name: String, val args: List<Ast>) : Ast {
    override fun evaluate(env: Map<String, Double>): Double {
        // 常量（无参数）
        return when (name) {
            "pi" -> PI
            "e" -> E
            else -> {
                val vals = args.map { it.evaluate(env) }
                evaluateFunc(name, vals)
            }
        }
    }

    private fun evaluateFunc(name: String, v: List<Double>): Double = when (name) {
        // 三角函数（弧度）
        "sin" -> sin(v[0])
        "cos" -> cos(v[0])
        "tan" -> tan(v[0])
        "asin" -> asin(v[0])
        "acos" -> acos(v[0])
        "atan" -> atan(v[0])
        "sinh" -> sinh(v[0])
        "cosh" -> cosh(v[0])
        "tanh" -> tanh(v[0])
        // 指数对数
        "exp" -> exp(v[0])
        "ln" -> ln(v[0])
        "log" -> log10(v[0])         // log 默认 10 进制（工程惯例）
        "log10" -> log10(v[0])
        "log2" -> log2(v[0])
        // 幂与根
        "sqrt" -> sqrt(v[0])
        "cbrt" -> Math.cbrt(v[0])
        "abs" -> abs(v[0])
        "sign" -> sign(v[0])
        // 取整
        "floor" -> floor(v[0])
        "ceil" -> ceil(v[0])
        "round" -> round(v[0])
        "trunc" -> { val x = v[0]; if (x >= 0) floor(x) else ceil(x) }
        // 角度转换
        "deg" -> Math.toDegrees(v[0])
        "rad" -> Math.toRadians(v[0])
        // 二元函数
        "pow" -> v[0].pow(v[1])
        "atan2" -> atan2(v[0], v[1])
        "min" -> minOf(v[0], v[1])
        "max" -> maxOf(v[0], v[1])
        "hypot" -> hypot(v[0], v[1])
        "mod" -> if (v[1] == 0.0) Double.NaN else v[0] % v[1]
        "logb" -> log(v[1], v[0])    // log_base(x)：logb(b, x) = ln(x)/ln(b)
        // 三元
        "clamp" -> v[0].coerceIn(v[1], v[2])
        "lerp" -> v[0] + (v[1] - v[0]) * v[2]
        else -> throw PlotExpressionException("未知函数: $name(${v.size} 参数)")
    }
}

// ---------------------------------------------------------------------------
// 语法分析（递归下降，运算符优先级）
// 优先级（从低到高）：加减 → 乘除模 → 幂（右结合） → 一元 → 主表达式
// ---------------------------------------------------------------------------

private class Parser(private val tokens: List<Token>) {
    private var pos = 0

    fun parseExpression(): Ast = parseAddSub()

    private fun parseAddSub(): Ast {
        var left = parseMulDiv()
        while (peek().type == TokenType.Plus || peek().type == TokenType.Minus) {
            val op = consume().value
            val right = parseMulDiv()
            left = BinaryNode(op, left, right)
        }
        return left
    }

    private fun parseMulDiv(): Ast {
        var left = parsePower()
        while (peek().type == TokenType.Star || peek().type == TokenType.Slash || peek().type == TokenType.Percent) {
            val op = consume().value
            val right = parsePower()
            left = BinaryNode(op, left, right)
        }
        return left
    }

    /** 幂运算：右结合（2^3^2 = 2^9 = 512） */
    private fun parsePower(): Ast {
        val base = parseUnary()
        if (peek().type == TokenType.Caret) {
            consume()
            val exp = parsePower()  // 右结合：递归
            return BinaryNode("^", base, exp)
        }
        return base
    }

    private fun parseUnary(): Ast {
        if (peek().type == TokenType.Minus || peek().type == TokenType.Plus) {
            val op = consume().value
            return UnaryNode(op, parseUnary())  // 支持连续一元：- -x
        }
        return parsePrimary()
    }

    private fun parsePrimary(): Ast {
        val t = peek()
        return when (t.type) {
            TokenType.Number -> {
                consume()
                val v = t.value.toDoubleOrNull()
                    ?: throw PlotExpressionException("非法数字: ${t.value}")
                NumNode(v)
            }
            TokenType.Identifier -> {
                consume()
                if (peek().type == TokenType.LParen) {
                    consume()  // 吃掉 (
                    val args = mutableListOf<Ast>()
                    if (peek().type != TokenType.RParen) {
                        args += parseExpression()
                        while (peek().type == TokenType.Comma) {
                            consume()
                            args += parseExpression()
                        }
                    }
                    expect(TokenType.RParen)
                    FuncNode(t.value, args)
                } else {
                    // 标识符无括号：变量或常量
                    when (t.value) {
                        "pi", "PI", "Pi" -> FuncNode("pi", emptyList())
                        "e", "E" -> FuncNode("e", emptyList())
                        else -> VarNode(t.value)
                    }
                }
            }
            TokenType.LParen -> {
                consume()
                val e = parseExpression()
                expect(TokenType.RParen)
                e
            }
            else -> throw PlotExpressionException("意外符号 '${t.value}' 在位置 ${t.pos}")
        }
    }

    private fun peek(): Token = tokens[pos]
    private fun consume(): Token = tokens[pos++]
    private fun expect(type: TokenType) {
        if (peek().type != type) {
            throw PlotExpressionException("期望 $type，得到 ${peek().type} 在位置 ${peek().pos}")
        }
        pos++
    }
}
