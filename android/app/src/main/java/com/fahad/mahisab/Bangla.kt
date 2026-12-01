package com.fahad.mahisab

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Bangla {
    private const val BN_DIGITS = "০১২৩৪৫৬৭৮৯"

    /** 1500 -> ১৫০০ */
    fun toBn(s: String): String =
        s.map { c -> if (c in '0'..'9') BN_DIGITS[c - '0'] else c }.joinToString("")

    /** ১৫০০ -> 1500 */
    fun toEn(s: String): String =
        s.map { c ->
            val i = BN_DIGITS.indexOf(c)
            if (i >= 0) '0' + i else c
        }.joinToString("")

    /** Speech engines sometimes send ড় / য় as two code points; make them one. */
    private fun norm(s: String): String =
        s.replace("ড়", "ড়")
            .replace("ঢ়", "ঢ়")
            .replace("য়", "য়")

    fun today(): String =
        toBn(SimpleDateFormat("d MMMM yyyy", Locale("bn", "BD")).format(Date()))

    /** 10000.0 -> ৳ ১০,০০০ */
    fun taka(n: Double): String {
        val nf = NumberFormat.getNumberInstance(Locale.US)
        nf.maximumFractionDigits = 2
        return "৳ " + toBn(nf.format(n))
    }

    /** 1500.0 -> "1500", 12.5 -> "12.5" */
    fun plain(n: Double): String =
        if (n % 1.0 == 0.0) n.toLong().toString() else n.toString()

    private val words: Map<String, Double> = mapOf(
        "দেড়" to 1.5, "আড়াই" to 2.5,
        "এক" to 1.0, "দুই" to 2.0, "দু" to 2.0, "তিন" to 3.0, "চার" to 4.0, "পাঁচ" to 5.0,
        "ছয়" to 6.0, "সাত" to 7.0, "আট" to 8.0, "নয়" to 9.0, "দশ" to 10.0
    ).mapKeys { norm(it.key) }

    private val units: Map<String, Double> = mapOf(
        "লাখ" to 100000.0, "লক্ষ" to 100000.0, "হাজার" to 1000.0,
        "শো" to 100.0, "শত" to 100.0, "শ" to 100.0
    ).mapKeys { norm(it.key) }

    private val half = norm("সাড়ে")
    private val numberRe = Regex("\\d+(\\.\\d+)?")
    private val stuckRe = Regex("^(\\d+(?:\\.\\d+)?)(লাখ|লক্ষ|হাজার|শো|শত|শ)$")

    /**
     * Turns spoken/typed amount into a number.
     * "৫০০", "৫০০ টাকা", "১,৫০০", "৫ হাজার", "দেড় হাজার", "সাড়ে ৩ হাজার", "২ লাখ ৫০ হাজার"
     * Returns null if it can't understand (e.g. a name).
     */
    fun parseAmount(text: String): Double? {
        val s = norm(toEn(text))
            .replace(Regex("টাকা|taka", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("[,৳।]"), " ")
            .trim()

        val compact = s.replace(Regex("\\s"), "")
        if (compact.matches(numberRe)) return compact.toDouble()

        var total = 0.0
        var current: Double? = null
        var isHalf = false
        var matched = false

        for (tok in s.split(Regex("\\s+")).filter { it.isNotEmpty() }) {
            if (tok == half) { isHalf = true; continue }

            val stuck = stuckRe.find(tok)
            if (stuck != null) {
                val base = stuck.groupValues[1].toDouble() + (if (isHalf) 0.5 else 0.0)
                total += base * units.getValue(stuck.groupValues[2])
                isHalf = false; matched = true
                continue
            }

            val num = tok.toDoubleOrNull() ?: words[tok]
            if (num != null) {
                current = (current ?: 0.0) + num
                matched = true
                continue
            }

            val unit = units[tok]
            if (unit != null) {
                val base = (current ?: 1.0) + (if (isHalf) 0.5 else 0.0)
                total += base * unit
                current = null; isHalf = false; matched = true
            }
        }
        current?.let { total += it }
        return if (matched && total > 0) Math.round(total * 100) / 100.0 else null
    }
}
