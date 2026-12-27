package com.bennyhuo.kotlin.source.printer.compose

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StringLiteralsTest {

    @Test
    fun escapeCharactersHandlesSpecialAndPlainStrings() {
        assertEquals("plain", "plain".escapeCharacters())
        assertEquals("a\\nb\\tc", "a\nb\tc".escapeCharacters())
        assertEquals("\\'quoted\\'", "'quoted'".escapeCharacters())
        assertEquals("a\\\\b", "a\\b".escapeCharacters())
    }

    @Test
    fun rawStringPreferredReturnsFalseOnSpecialCharacters() {
        assertFalse("line1\nline2\n\tindented".rawStringPreferred()!!)
        assertFalse("line1\nline2\n\$dollar".rawStringPreferred()!!)
        assertFalse("line1\r\nline2\r\nline3".rawStringPreferred()!!)
        assertFalse("line1\nline2\n\bback".rawStringPreferred()!!)
    }

    @Test
    fun rawStringPreferredReturnsTrueForMultiLineContent() {
        val multiLine = "first\nsecond\nthird"
        assertTrue(multiLine.rawStringPreferred()!!)
    }

    @Test
    fun rawStringPreferredReturnsNullForShortOrMostlyBlankStrings() {
        assertNull("single line".rawStringPreferred())
        assertNull("line1\nline2".rawStringPreferred())
        assertNull("line1\n   \nline2".rawStringPreferred())
        assertNull("".rawStringPreferred())
    }
}
