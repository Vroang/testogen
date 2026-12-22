package com.testogen.app.export

import org.junit.Assert.assertEquals
import org.junit.Test

/** Правила переноса строк — как в Word. Каждый символ здесь шириной 1. */
class TextBreakerTest {
    private fun breakAt(text: String, width: Int) =
        TextBreaker.clean(text).let { TextBreaker.lines(it, FloatArray(it.length) { 1f }, width.toFloat()) }

    @Test
    fun breaksAfterSpace() {
        assertEquals(listOf("один два", "три"), breakAt("один два три", 10))
        assertEquals("пробел в конце может вылезать за край", listOf("один", "два"), breakAt("один два", 4))
        assertEquals(listOf("один"), breakAt("один", 4))
        assertEquals(listOf(""), breakAt("", 4))
    }

    @Test
    fun breaksAfterHyphenAndDash() {
        assertEquals(listOf("форма государственно-", "территориального"), breakAt("форма государственно-территориального", 25))
        assertEquals(listOf("в 1700–", "1721 гг."), breakAt("в 1700–1721 гг.", 8))
        assertEquals("дефис, который не помещается, строку не заканчивает", listOf("бело-сине-", "красный"), breakAt("бело-сине-красный", 11))
        assertEquals(listOf("да", "бело-", "сине-"), breakAt("да бело-сине-", 6))
    }

    @Test
    fun doesNotBreakInsideOtherWords() {
        assertEquals(listOf("права", "и/или"), breakAt("права и/или", 8))
        assertEquals(listOf("это", "А.С.Пушкин"), breakAt("это А.С.Пушкин", 10))
        val nbsp = Char(0xA0)
        assertEquals(listOf("всего", "100${nbsp}000"), breakAt("всего 100${nbsp}000", 10))
    }

    @Test
    fun cutsTooLongWord() {
        assertEquals(listOf("а", "ббббб", "ббб в"), breakAt("а бббббббб в", 5))
        assertEquals("слишком узко — по букве на строку, без зависания", listOf("а", "б"), breakAt("аб", 0))
    }

    @Test
    fun newLineIsSpace() = assertEquals(listOf("один два"), breakAt("один\nдва", 10))
}
