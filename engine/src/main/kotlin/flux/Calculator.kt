package flux

import java.math.BigDecimal
import kotlin.math.pow

fun number(n: Double): String {
    require(n.isFinite()) { "Undefined result" }
    return BigDecimal.valueOf(n)
        .round(java.math.MathContext(13))
        .stripTrailingZeros()
        .toPlainString()
}

/** Recursive descent. Percent is a postfix fraction. Input and nesting are bounded. */
class Calculator(raw: String) {
    private val s = raw.replace('×', '*').replace('÷', '/').replace('−', '-').trim()
    private var i = 0

    private fun eat(c: Char): Boolean {
        while (s.getOrNull(i)?.isWhitespace() == true) i++
        if (s.getOrNull(i) != c) return false
        i++
        return true
    }

    private fun factor(depth: Int): Double {
        require(depth < 48) { "Expression too deep" }
        if (eat('-')) return -factor(depth + 1)
        if (eat('+')) return factor(depth + 1)
        var v =
            if (eat('(')) sum(depth + 1).also { require(eat(')')) }
            else {
                val start = i
                while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
                s.substring(start, i).toDouble()
            }
        if (eat('%')) v /= 100
        if (eat('^')) v = v.pow(factor(depth + 1))
        require(v.isFinite()) { "Undefined result" }
        return v
    }

    private fun product(d: Int): Double {
        var v = factor(d)
        while (true) when {
            eat('*') -> v *= factor(d)
            eat('/') -> v /= factor(d)
            else -> return v
        }
    }

    private fun sum(d: Int): Double {
        var v = product(d)
        while (true) when {
            eat('+') -> v += product(d)
            eat('-') -> v -= product(d)
            else -> return v
        }
    }

    fun evaluate(): String {
        require(s.length in 1..256) { "Use 1–256 characters" }
        val n = sum(0)
        require(i == s.length) { "Unexpected token" }
        return number(n)
    }
}
