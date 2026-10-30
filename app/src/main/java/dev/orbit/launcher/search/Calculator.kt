package dev.orbit.launcher.search

import java.math.BigDecimal
import java.math.MathContext
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.cbrt
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Evaluates what people type into a search box: "24*7", "2^10", "sqrt(2)", "15% of 80",
 * "50 + 10%", "sin(30°)", "5!", "1,5 × 4". Returns null for anything that isn't clearly a
 * calculation, so typing an app name like "2048" or "1Password" never shows a result.
 */
object Calculator {

    data class Result(val expression: String, val value: String)

    fun evaluate(input: String): Result? {
        val text = input.trim().removeSuffix("=").trim()
        if (text.isEmpty() || text.length > 200) return null
        val tokens = tokenize(text) ?: return null
        val parser = Parser(tokens)
        val value = try {
            parser.parseAll()
        } catch (e: CalcError) {
            return null
        }
        if (!parser.didWork || value.isNaN() || value.isInfinite()) return null
        return Result(text, format(value))
    }

    fun format(v: Double): String {
        if (v == 0.0) return "0"
        val a = abs(v)
        if (a >= 1e15 || a < 1e-9) {
            val s = String.format(Locale.US, "%.9e", v)
            val (mantissa, exponent) = s.split('e')
            val m = mantissa.trimEnd('0').trimEnd('.')
            return "${m}e${exponent.toInt()}"
        }
        return BigDecimal(v).round(MathContext(12)).stripTrailingZeros().toPlainString()
    }

    // ------------------------------------------------------------------ lexer

    private sealed class Tok {
        data class Num(val v: Double) : Tok()
        data class Op(val c: Char) : Tok()
        data class Id(val name: String) : Tok()
    }

    private class CalcError : Exception()

    private fun tokenize(s: String): List<Tok>? {
        val out = ArrayList<Tok>()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            when {
                c.isWhitespace() -> i++
                c.isDigit() || ((c == '.' || c == ',') && i + 1 < s.length && s[i + 1].isDigit()) -> {
                    val start = i
                    var seenDot = false
                    while (i < s.length && (s[i].isDigit() || ((s[i] == '.' || s[i] == ',') && !seenDot))) {
                        if (s[i] == '.' || s[i] == ',') seenDot = true
                        i++
                    }
                    // scientific notation: 1e3, 2.5E-4
                    if (i + 1 < s.length && (s[i] == 'e' || s[i] == 'E')) {
                        val j = if (s[i + 1] == '-' || s[i + 1] == '+') i + 2 else i + 1
                        if (j < s.length && s[j].isDigit()) {
                            i = j
                            while (i < s.length && s[i].isDigit()) i++
                        }
                    }
                    val num = s.substring(start, i).replace(',', '.').toDoubleOrNull() ?: return null
                    out += Tok.Num(num)
                }
                // "3 x 4" / "3x4": x means multiply when it sits between numbers
                (c == 'x' || c == 'X') && out.lastOrNull().let { it is Tok.Num || (it is Tok.Op && it.c == ')') } &&
                    (i + 1 >= s.length || !s[i + 1].isLetter()) -> {
                    out += Tok.Op('*')
                    i++
                }
                c.isLetter() && c != 'π' -> {
                    val start = i
                    while (i < s.length && (s[i].isLetterOrDigit())) i++
                    out += Tok.Id(s.substring(start, i).lowercase())
                }
                else -> {
                    val op = when (c) {
                        '+', '-', '*', '/', '^', '%', '!', '(', ')', '√', '°', 'π' -> c
                        '×', '·', '∙', 'x' -> '*'
                        '÷', ':' -> '/'
                        '−', '–' -> '-'
                        else -> return null
                    }
                    if (op == 'π') out += Tok.Id("pi") else out += Tok.Op(op)
                    i++
                }
            }
        }
        // "of" as in "15% of 80" means multiply
        return out.map { if (it is Tok.Id && it.name == "of") Tok.Op('*') else it }
    }

    // ----------------------------------------------------------------- parser

    private val functions: Map<String, (Double) -> Double> = mapOf(
        "sqrt" to ::sqrt, "cbrt" to ::cbrt,
        "sin" to ::sin, "cos" to ::cos, "tan" to ::tan,
        "asin" to ::asin, "acos" to ::acos, "atan" to ::atan,
        "arcsin" to ::asin, "arccos" to ::acos, "arctan" to ::atan,
        "ln" to ::ln, "log" to ::log10, "lg" to ::log10, "log2" to ::log2,
        "abs" to ::abs, "exp" to ::exp,
        "floor" to ::floor, "ceil" to ::ceil, "round" to ::round,
    )
    private val constants = mapOf("pi" to PI, "e" to Math.E, "tau" to 2 * PI)

    /** A value plus whether it was written as a bare percentage ("10%"). */
    private class V(val v: Double, val pct: Boolean = false)

    private class Parser(private val t: List<Tok>) {
        var pos = 0
        /** True once we saw an operator or function, so a lone "42" isn't a "calculation". */
        var didWork = false

        fun parseAll(): Double {
            val v = expr().v
            if (pos != t.size) throw CalcError()
            return v
        }

        private fun peek(): Tok? = t.getOrNull(pos)
        private fun peekOp(c: Char) = (peek() as? Tok.Op)?.c == c

        private fun expr(): V {
            var left = term()
            while (true) {
                val op = (peek() as? Tok.Op)?.c
                if (op != '+' && op != '-') break
                pos++
                val right = term()
                didWork = true
                // "50 + 10%" means 55, like a phone calculator or Google
                val r = if (right.pct) left.v * right.v else right.v
                left = V(if (op == '+') left.v + r else left.v - r)
            }
            return left
        }

        private fun term(): V {
            var left = unary()
            while (true) {
                val next = peek()
                val op = (next as? Tok.Op)?.c
                left = when {
                    op == '*' || op == '/' -> {
                        pos++
                        val right = unary()
                        didWork = true
                        if (op == '*') V(left.v * right.v) else V(left.v / right.v)
                    }
                    // implicit multiplication: 2pi, 3(4+1), 2sqrt(9)
                    next is Tok.Id || op == '(' || op == '√' -> {
                        val right = unary()
                        didWork = true
                        V(left.v * right.v)
                    }
                    else -> return left
                }
            }
        }

        private fun unary(): V {
            if (peekOp('-')) { pos++; val v = unary(); return V(-v.v, v.pct) }
            if (peekOp('+')) { pos++; return unary() }
            return power()
        }

        private fun power(): V {
            val base = postfix()
            if (peekOp('^')) {
                pos++
                didWork = true
                val exp = unary()
                return V(base.v.pow(exp.v))
            }
            return base
        }

        private fun postfix(): V {
            var v = primary()
            while (true) {
                v = when {
                    peekOp('!') -> { pos++; didWork = true; V(factorial(v.v)) }
                    peekOp('%') -> { pos++; didWork = true; V(v.v / 100.0, pct = true) }
                    peekOp('°') -> { pos++; didWork = true; V(v.v * PI / 180.0) }
                    else -> return v
                }
            }
        }

        private fun primary(): V {
            when (val tok = peek() ?: throw CalcError()) {
                is Tok.Num -> { pos++; return V(tok.v) }
                is Tok.Op -> when (tok.c) {
                    '(' -> {
                        pos++
                        val v = expr()
                        if (peekOp(')')) pos++ // tolerate a missing ")" while typing
                        return V(v.v)
                    }
                    '√' -> { pos++; didWork = true; return V(sqrt(postfix().v)) }
                    else -> throw CalcError()
                }
                is Tok.Id -> {
                    pos++
                    functions[tok.name]?.let { f ->
                        didWork = true
                        return V(f(power().v))
                    }
                    constants[tok.name]?.let { return V(it) }
                    throw CalcError()
                }
            }
        }

        private fun factorial(n: Double): Double {
            if (n < 0 || n != floor(n) || n > 170) throw CalcError()
            var r = 1.0
            for (i in 2..n.toInt()) r *= i
            return r
        }
    }
}
