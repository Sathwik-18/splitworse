package com.splitworse.app.domain

import kotlin.math.abs

/**
 * All money in the app is a Long count of paise: ₹12.50 is 1250.
 * Never use Double for money: 0.1 + 0.2 != 0.3 in floating point.
 */
object Money {

    /** 123456789 -> "₹12,34,567.89" (Indian grouping). Whole rupees drop the ".00". */
    fun format(paise: Long, symbol: Boolean = true): String {
        val sign = if (paise < 0) "-" else ""
        val rupees = abs(paise) / 100
        val rest = abs(paise) % 100
        val digits = rupees.toString()
        val grouped = if (digits.length <= 3) digits else {
            val head = digits.dropLast(3)
            val tail = digits.takeLast(3)
            head.reversed().chunked(2).joinToString(",").reversed() + "," + tail
        }
        val decimals = if (rest == 0L) "" else "." + rest.toString().padStart(2, '0')
        return sign + (if (symbol) "₹" else "") + grouped + decimals
    }

    /** Text for an input field: 1250 -> "12.50", 1200 -> "12". */
    fun plain(paise: Long): String {
        val sign = if (paise < 0) "-" else ""
        val r = abs(paise) / 100
        val p = abs(paise) % 100
        return sign + if (p == 0L) r.toString() else "$r.${p.toString().padStart(2, '0')}"
    }

    /**
     * "1,200.5" -> 120050. Accepts commas, spaces and a ₹ sign. More than 2 decimals
     * (GST maths like 118.236) rounds to the nearest paisa.
     * Returns null for anything else (empty, letters, negative).
     */
    fun parse(input: String): Long? {
        val s = input.replace(",", "").replace("₹", "").trim()
        if (!Regex("""\d{0,10}(\.\d*)?""").matches(s) || s.none { it.isDigit() }) return null
        val parts = s.split(".")
        val whole = parts[0].ifEmpty { "0" }.toLong()
        val digits = parts.getOrNull(1).orEmpty()
        var frac = digits.padEnd(2, '0').take(2).toLong()
        if (digits.length > 2 && digits[2] >= '5') frac++
        return whole * 100 + frac
    }

    /**
     * Cleans what's typed into an amount box. Phone keyboards often have "," as the decimal
     * key, so a comma becomes a point; only the first point is kept, and anything that
     * isn't a digit is dropped.
     */
    fun cleanInput(typed: String): String {
        val s = typed.replace(',', '.').filter { it.isDigit() || it == '.' }
        val dot = s.indexOf('.')
        return if (dot < 0) s else s.substring(0, dot + 1) + s.substring(dot + 1).replace(".", "")
    }

    /** Like [parse] but allows a leading minus sign (used for split adjustments). */
    fun parseSigned(input: String): Long? {
        val s = input.trim()
        return if (s.startsWith("-")) parse(s.drop(1))?.let { -it } else parse(s)
    }
}
