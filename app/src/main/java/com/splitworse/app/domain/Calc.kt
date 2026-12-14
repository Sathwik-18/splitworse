package com.splitworse.app.domain

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Every amount box adds and subtracts: "360.95+120" (biryani plus a drink), "1500-200".
 * Exact decimal maths (no floats), rounded to the paisa only at the end.
 */
object Calc {
    /** True if the text is a sum rather than a plain number, so the box shows "= ₹…". */
    fun isExpression(text: String) = text.trim().drop(1).any { it == '+' || it == '−' || it == '-' }

    /** Cleans what's typed: comma → point (many keyboards), - → −, drops anything else. */
    fun cleanInput(typed: String): String = buildString {
        for (c in typed) when (c) {
            ',' -> append('.')
            '-' -> append('−')
            in "0123456789.+−" -> append(c)
        }
    }

    /**
     * The value in paise, or null if it isn't a valid sum or comes out negative.
     * With [lenient], an unfinished end ("250+") is ignored, for live totals while typing.
     */
    fun paise(text: String, lenient: Boolean = false): Long? {
        var s = cleanInput(text.replace("₹", "").replace(" ", ""))
        if (lenient) s = s.trimEnd { it == '+' || it == '−' || it == '.' }
        if (s.isEmpty()) return null
        var total = BigDecimal.ZERO
        var i = 0
        while (i < s.length) {
            var sign = 1
            if (s[i] == '+' || s[i] == '−') { if (s[i] == '−') sign = -1; i++ }
            val start = i
            while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
            val num = s.substring(start, i)
            if (num.isEmpty() || num == "." || num.count { it == '.' } > 1) return null
            total += BigDecimal(if (num.startsWith(".")) "0$num" else num).let { if (sign < 0) it.negate() else it }
        }
        if (total.signum() < 0) return null
        val p = total.movePointRight(2).setScale(0, RoundingMode.HALF_UP)
        return if (p.toBigInteger().bitLength() > 50) null else p.toLong()
    }
}

/**
 * "Round to whole ₹": each share is rounded to the nearest rupee, and whatever that leaves
 * over or short (a few paise) goes to [payer], so the shares still add up to [total] exactly.
 * If the payer isn't in the split and would end up with a negative share, the biggest share
 * takes it instead.
 */
fun roundShares(shares: Map<String, Long>, total: Long, payer: String): Map<String, Long> {
    val out = LinkedHashMap<String, Long>()
    for ((id, v) in shares) out[id] = Math.floorDiv(v + 50, 100L) * 100
    val diff = total - out.values.sum()
    if (diff == 0L) return out.filterValues { it != 0L }
    val who = if ((out[payer] ?: 0L) + diff >= 0) payer else out.maxBy { it.value }.key
    out[who] = (out[who] ?: 0L) + diff
    return out.filterValues { it != 0L }
}
