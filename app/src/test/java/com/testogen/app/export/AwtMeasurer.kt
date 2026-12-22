package com.testogen.app.export

import java.awt.Font
import java.awt.font.FontRenderContext

/** Измерение настоящим Times New Roman (на компьютере) — для сверки с Word/LibreOffice. Строки режет тот же код, что на телефоне. */
class AwtMeasurer : TextMeasurer {
    private val frc = FontRenderContext(null, true, true)
    override fun lines(text: String, widthPt: Float, sizePt: Float, bold: Boolean): Int {
        if (text.isEmpty()) return 1
        val font = Font("Times New Roman", if (bold) Font.BOLD else Font.PLAIN, 1).deriveFont(sizePt)
        val clean = TextBreaker.clean(text)
        val glyphs = font.createGlyphVector(frc, clean)
        return TextBreaker.lines(clean, FloatArray(clean.length) { glyphs.getGlyphMetrics(it).advanceX }, widthPt).size
    }
}
