package com.timewgui.domain.export

import java.text.Bidi
import java.text.Normalizer

/** Shown for control characters and for characters the font has no glyph for. */
internal const val PLACEHOLDER = '\u25A1'

private const val LAM = 0x0644
private const val TATWEEL = 0x0640

/**
 * Converts text to the characters to draw from left to right. PDFBox draws characters in the order
 * given and does not join Arabic letters, so both have to happen before the text reaches it.
 */
internal fun toVisualText(text: String, hasGlyph: (Int) -> Boolean): String {
    val printable = Normalizer.normalize(text, Normalizer.Form.NFC).mapCodePoints {
        if (isControl(it)) PLACEHOLDER.code else it
    }
    return reorder(joinArabic(printable, hasGlyph)).mapCodePoints {
        when {
            isInvisible(it) -> null
            hasGlyph(it) -> it
            else -> PLACEHOLDER.code
        }
    }
}

private fun String.mapCodePoints(transform: (Int) -> Int?): String = buildString {
    this@mapCodePoints.codePoints().forEach { cp -> transform(cp)?.let(::appendCodePoint) }
}

private fun isControl(cp: Int) = when (Character.getType(cp).toByte()) {
    Character.CONTROL, Character.LINE_SEPARATOR, Character.PARAGRAPH_SEPARATOR -> true
    else -> false
}

/** Joiners, direction marks and emoji variation selectors, which have no appearance of their own. */
private fun isInvisible(cp: Int) =
    Character.getType(cp).toByte() == Character.FORMAT || cp in 0xFE00..0xFE0F

private fun isMark(cp: Int) = Character.getType(cp).toByte() == Character.NON_SPACING_MARK

private enum class Form { ISOLATED, FINAL, INITIAL, MEDIAL }

/** Unicode's presentation forms, keyed by the letter (or lam-alef pair) they represent. */
private val arabicForms: Map<String, Map<Form, Int>> by lazy {
    val forms = mutableMapOf<String, MutableMap<Form, Int>>()
    for (cp in (0xFB50..0xFDFF) + (0xFE70..0xFEFC)) {
        val name = Character.getName(cp) ?: continue
        val form = Form.entries.find { name.endsWith("${it.name} FORM") } ?: continue
        val base = Normalizer.normalize(Character.toString(cp), Normalizer.Form.NFKC)
        val isLamAlef = base.length == 2 && base[0].code == LAM && base[1] in "\u0622\u0623\u0625\u0627"
        if (base.length == 1 || isLamAlef) forms.getOrPut(base) { mutableMapOf() }[form] = cp
    }
    forms
}

private fun joinArabic(text: String, hasGlyph: (Int) -> Boolean): String {
    if (text.none { it in '\u0600'..'\u06FF' }) return text

    fun formsOf(cp: Int) = arabicForms[Character.toString(cp)].orEmpty()
    fun joinsNext(cp: Int?) = cp != null && (cp == TATWEEL || Form.INITIAL in formsOf(cp))
    fun joinsPrevious(cp: Int?) = cp != null && (cp == TATWEEL || Form.FINAL in formsOf(cp))

    val cps = text.codePoints().toArray()
    return buildString {
        var previous: Int? = null
        var i = 0
        while (i < cps.size) {
            val cp = cps[i]
            if (isMark(cp)) {
                appendCodePoint(cp)
                i++
                continue
            }
            val lamAlef = if (cp == LAM && i + 1 < cps.size) {
                arabicForms[Character.toString(cp) + Character.toString(cps[i + 1])]
            } else null
            val length = if (lamAlef != null) 2 else 1
            val forms = lamAlef ?: formsOf(cp)
            val next = cps.drop(i + length).firstOrNull { !isMark(it) }

            val afterPrevious = joinsNext(previous) && Form.FINAL in forms
            val beforeNext = joinsPrevious(next) && Form.INITIAL in forms
            val form = when {
                afterPrevious && beforeNext -> Form.MEDIAL
                afterPrevious -> Form.FINAL
                beforeNext -> Form.INITIAL
                else -> Form.ISOLATED
            }
            val glyph = forms[form]?.takeIf(hasGlyph)
            if (glyph != null) appendCodePoint(glyph) else repeat(length) { appendCodePoint(cps[i + it]) }

            previous = cps[i + length - 1]
            i += length
        }
    }
}

/** Puts right-to-left runs into the order in which they are drawn from the left. */
private fun reorder(text: String): String {
    if (!Bidi.requiresBidi(text.toCharArray(), 0, text.length)) return text
    val bidi = Bidi(text, Bidi.DIRECTION_DEFAULT_LEFT_TO_RIGHT)
    val levels = ByteArray(bidi.runCount) { bidi.getRunLevel(it).toByte() }
    val runs = Array<Any>(bidi.runCount) { run ->
        val content = text.substring(bidi.getRunStart(run), bidi.getRunLimit(run))
        if (levels[run] % 2 == 0) content else reverse(content)
    }
    Bidi.reorderVisually(levels, 0, runs, 0, runs.size)
    return runs.joinToString("")
}

/** Reverses text, keeping combining marks behind their letter and turning brackets around. */
private fun reverse(text: String): String {
    val clusters = mutableListOf<String>()
    text.codePoints().forEach { cp ->
        val char = Character.toString(cp)
        if (isMark(cp) && clusters.isNotEmpty()) clusters[clusters.lastIndex] += char
        else clusters += mirrored[char] ?: char
    }
    return clusters.asReversed().joinToString("")
}

private val mirrored = listOf("()", "[]", "{}", "<>", "«»").flatMap {
    listOf(it.take(1) to it.drop(1), it.drop(1) to it.take(1))
}.toMap()
