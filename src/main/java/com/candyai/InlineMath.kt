package com.candyai

// Short maths inside a sentence ($x = 2$) is turned into plain characters; equations on their own line are drawn by MdMath.

private val inline = Regex("""\$\$(?!\s)([^$\n]+?)(?<!\s)\$\$|\$(?!\s)([^$\n]+?)(?<!\s)\$(?![0-9])""")
private val fraction = Regex("""\\d?frac\{([^{}]*)\}\{([^{}]*)\}""")
private val root = Regex("""\\sqrt\{([^{}]*)\}""")
private val symbols = listOf(
    "\\implies" to "⇒", "\\Rightarrow" to "⇒", "\\rightarrow" to "→", "\\times" to "×", "\\cdot" to "·", "\\div" to "÷",
    "\\pm" to "±", "\\neq" to "≠", "\\leq" to "≤", "\\geq" to "≥", "\\le" to "≤", "\\ge" to "≥", "\\approx" to "≈",
    "\\infty" to "∞", "\\pi" to "π", "\\theta" to "θ", "\\alpha" to "α", "\\beta" to "β", "\\Delta" to "Δ",
    "\\left" to "", "\\right" to "", "\\quad" to " ", "\\," to " ",
)
private val powers = mapOf('0' to '⁰', '1' to '¹', '2' to '²', '3' to '³', '4' to '⁴', '5' to '⁵', '6' to '⁶', '7' to '⁷', '8' to '⁸', '9' to '⁹')

private fun plain(tex: String): String {
    var s = fraction.replace(tex) { "(${it.groupValues[1]})/(${it.groupValues[2]})" }
    s = root.replace(s) { "√(${it.groupValues[1]})" }
    for ((from, to) in symbols) s = s.replace(from, to)
    s = Regex("""\^\{?([0-9])\}?""").replace(s) { powers.getValue(it.groupValues[1][0]).toString() }
    return s.replace("{", "").replace("}", "")
}

internal fun inlineMath(line: String): String {
    if ('$' !in line || '`' in line) return line
    return inline.replace(line) {
        val body = it.groupValues[1].ifEmpty { it.groupValues[2] }
        // Arabic words between two dollar signs are a sentence about money, not maths.
        // The invisible marks keep the maths reading left to right inside an Arabic line.
        if (body.any { ch -> ch in '\u0600'..'\u06FF' }) it.value else "\u2066" + plain(body) + "\u2069"
    }
}
