package com.testogen.app.export

/**
 * Разбивает текст на строки по правилам Word (сверено с Microsoft Word 16):
 * - перенести можно после пробела и после любого дефиса или тире — «государственно-|территориального», «1700–|1721»;
 *   после косой черты, точки, двоеточия и других знаков — нельзя;
 * - пробелы в конце строки могут вылезать за край;
 * - слово длиннее строки начинается с новой строки и режется по буквам.
 *
 * Свой разбор вместо системного: на Android 15 системный не переносит слова после дефиса,
 * и вопросы в предпросмотре стояли не там, где в файле.
 */
object TextBreaker {

    /** Начала строк. [widths] — ширина каждого символа [text], [maxWidth] — в тех же единицах. */
    fun starts(text: CharSequence, widths: FloatArray, maxWidth: Float): List<Int> {
        val starts = mutableListOf(0)
        var start = 0
        var breakAt = -1 // последнее место, где можно перенести текущую строку
        var width = 0f
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (i > start && canBreakBefore(text, i)) breakAt = i
            if (!isSpace(c) && i > start && width + widths[i] > maxWidth) {
                // Пара символов (эмодзи) занимает одно место — не разрывать
                val next = if (breakAt > start) breakAt else if (c.isLowSurrogate() && i - 1 > start) i - 1 else i
                starts += next
                start = next
                breakAt = -1
                width = 0f
                i = next
                continue
            }
            width += widths[i]
            i++
        }
        return starts
    }

    fun lines(text: String, widths: FloatArray, maxWidth: Float): List<String> {
        val starts = starts(text, widths, maxWidth)
        return starts.mapIndexed { n, from -> text.substring(from, starts.getOrElse(n + 1) { text.length }).trimEnd(' ') }
    }

    /** Переводы строк и табуляции внутри вопроса Word показывает обычным пробелом. */
    fun clean(text: String): String = if (text.any { it != ' ' && isSpace(it) }) text.map { if (isSpace(it)) ' ' else it }.joinToString("") else text

    private fun canBreakBefore(text: CharSequence, i: Int): Boolean {
        val prev = text[i - 1]
        return !isSpace(text[i]) && (isSpace(prev) || prev == '-' || prev == '–' || prev == '—')
    }

    /** Неразрывный пробел сюда не входит: по нему строку не переносят. */
    private fun isSpace(c: Char) = c == ' ' || c == '\n' || c == '\r' || c == '\t'
}
